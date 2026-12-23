# Startet auf dem Linux-Server einen eigenen, unsichtbaren Desktop für den angemeldeten Benutzer
# (oder findet den schon laufenden). Wird von Terminaler über SSH an "sh -s" geschickt.
#
#   sh -s start BREITExHÖHE | stop
#
# Letzte Zeile der Ausgabe:  TERMINALER <status> [Socket-Pfad oder Hinweis]
#   ready | started | missing-vnc | missing-desktop | failed | stopped
#
# Sicherheit: kein Netzwerk-Port. Der Desktop ist nur über einen Socket erreichbar, den ausschließlich
# der eigene Benutzer öffnen darf; Terminaler greift durch die SSH-Verbindung darauf zu.

action=${1:-start}
size=${2:-1280x800}
[ -r /etc/profile ] && . /etc/profile >/dev/null 2>&1

umask 077
dir="$HOME/.terminaler"
sock="$dir/desktop.sock"
auth="$dir/Xauthority"
log="$dir/desktop.log"
pidfile="$dir/desktop.pid"

say() { printf 'TERMINALER %s %s\n' "$1" "$2"; exit 0; }

mkdir -p "$dir" && chmod 700 "$dir" || say failed "Der Ordner $dir lässt sich nicht anlegen."

# Nur ein Start gleichzeitig
exec 9>"$dir/lock"
if command -v flock >/dev/null 2>&1; then flock -w 30 9; fi

# Läuft noch unser eigener VNC-Prozess? (PID könnte inzwischen neu vergeben sein)
vncpid=$(cat "$pidfile" 2>/dev/null)
running() {
  [ -n "$vncpid" ] && [ -S "$sock" ] && tr '\0' ' ' < "/proc/$vncpid/cmdline" 2>/dev/null | grep -qF -- "$sock"
}

if [ "$action" = stop ]; then
  if running; then kill "$vncpid" 2>/dev/null; fi
  say stopped ""
fi

if running; then say ready "$sock"; fi

command -v Xtigervnc >/dev/null 2>&1 || say missing-vnc ""

# Oberfläche wählen: Cinnamon (Standard bei Linux Mint), sonst eine andere installierte
if command -v cinnamon-session-cinnamon2d >/dev/null 2>&1; then
  session=cinnamon-session-cinnamon2d; name=X-Cinnamon; short=cinnamon2d
elif command -v cinnamon-session-cinnamon >/dev/null 2>&1; then
  session=cinnamon-session-cinnamon; name=X-Cinnamon; short=cinnamon
elif command -v mate-session >/dev/null 2>&1; then
  session=mate-session; name=MATE; short=mate
elif command -v startxfce4 >/dev/null 2>&1; then
  session=startxfce4; name=XFCE; short=xfce
else
  say missing-desktop ""
fi

rm -f "$sock" "$dir/display" "$auth"
cookie=$(mcookie)
xauth -q -f "$auth" add "$(uname -n)/unix:0" . "$cookie" >/dev/null 2>&1

# Eigener Prozess-Verbund (setsid), damit der Desktop das Trennen der SSH-Verbindung überlebt
setsid Xtigervnc -displayfd 3 -rfbport -1 -rfbunixpath "$sock" -rfbunixmode 0600 -SecurityTypes None \
  -auth "$auth" -nolisten tcp -geometry "$size" -depth 24 -desktop Terminaler -AlwaysShared \
  3>"$dir/display" 9>&- </dev/null >"$log" 2>&1 &
vncpid=$!

i=0
while [ ! -s "$dir/display" ] || [ ! -S "$sock" ]; do
  i=$((i + 1))
  if [ "$i" -gt 100 ] || ! kill -0 "$vncpid" 2>/dev/null; then
    say failed "$(tail -n 3 "$log" | tr '\n' ' ')"
  fi
  sleep 0.1
done
echo "$vncpid" > "$pidfile"
num=$(cat "$dir/display")
xauth -q -f "$auth" add "$(uname -n)/unix:$num" . "$cookie" >/dev/null 2>&1

unset WAYLAND_DISPLAY DBUS_SESSION_BUS_ADDRESS SESSION_MANAGER
export DISPLAY=":$num" XAUTHORITY="$auth" XDG_SESSION_TYPE=x11 GDK_BACKEND=x11 \
  XDG_CURRENT_DESKTOP="$name" XDG_SESSION_DESKTOP="$short" DESKTOP_SESSION="$short" \
  LIBGL_ALWAYS_SOFTWARE=1
cd "$HOME" || exit 1

# Eigener Nachrichten-Bus: So stört dieser Desktop eine Anmeldung direkt am Server nicht.
# Sitzung und Bildschirm gehören zusammen: Endet eines (z. B. durch Abmelden), wird auch das andere beendet,
# samt allen Hilfsprogrammen der Sitzung (kill 0 = die eigene, durch setsid angelegte Prozessgruppe).
setsid sh -c '
  dbus-run-session -- "$1" &
  session=$!
  while kill -0 "$2" 2>/dev/null && kill -0 "$session" 2>/dev/null; do sleep 2; done
  kill "$2" 2>/dev/null
  trap "" TERM
  kill -TERM 0
  sleep 2
  kill -KILL 0
' sh "$session" "$vncpid" 9>&- </dev/null >>"$log" 2>&1 &

say started "$sock"
