# Startet auf dem Linux-Server einen eigenen, unsichtbaren Desktop für den angemeldeten Benutzer
# (oder findet den schon laufenden). Wird von Terminaler über SSH an "sh -s" geschickt.
#
#   sh -s start BREITExHÖHE VERGRÖSSERUNG_IN_PROZENT | stop
#
# Letzte Zeile der Ausgabe:  TERMINALER <status> [Socket-Pfad oder Hinweis]
#   ready | started | missing-vnc | missing-desktop | failed | stopped
#
# Sicherheit: kein Netzwerk-Port. Der Desktop ist nur über einen Socket erreichbar, den ausschließlich
# der eigene Benutzer öffnen darf; Terminaler greift durch die SSH-Verbindung darauf zu.

action=${1:-start}
size=${2:-1280x800}
scale=${3:-100}
[ -r /etc/profile ] && . /etc/profile >/dev/null 2>&1

user_umask=$(umask) # für die Sitzung selbst; 077 gilt nur für die Dateien in ~/.terminaler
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

# Beendet eine frühere Sitzung samt allen Hilfsprogrammen und wartet, bis sie weg ist. Ohne das Warten startet
# Cinnamon nicht, wenn man den Desktop direkt nach dem Abmelden wieder öffnet.
end_session() {
  # Der VNC-Prozess hat eine eigene Prozessgruppe. Er kann auch ohne Socket-Datei noch laufen.
  if [ -n "$vncpid" ] && [ -r "/proc/$vncpid/cmdline" ] && tr '\0' ' ' < "/proc/$vncpid/cmdline" | grep -qF -- "$sock"; then
    kill "$vncpid" 2>/dev/null
  fi
  old=$(cat "$dir/session.pid" 2>/dev/null)
  rm -f "$dir/session.pid"
  [ -n "$old" ] && [ -r "/proc/$old/cmdline" ] || return 0
  # Gehört die Nummer wirklich noch zu unserer Sitzung?
  tr '\0' ' ' < "/proc/$old/cmdline" 2>/dev/null | grep -qF -- "$dir" || return 0
  kill -s TERM -- "-$old" 2>/dev/null
  n=0
  while kill -s 0 -- "-$old" 2>/dev/null; do
    n=$((n + 1))
    [ "$n" -eq 15 ] && kill -s KILL -- "-$old" 2>/dev/null
    [ "$n" -ge 40 ] && break
    sleep 0.1
  done
}

if [ "$action" = stop ]; then
  if running; then kill "$vncpid" 2>/dev/null; fi
  end_session
  say stopped ""
fi

# Vergrößerung: Das Bild kommt in echten Bildschirmpixeln an (scharf). Damit Schrift und Leisten bei einer
# Windows-Anzeige von z. B. 150 % nicht winzig sind, vergrößert Cinnamon selbst. Die Werte landen in einer
# eigenen Einstellungs-Datenbank; alles andere kommt aus den normalen Einstellungen des Benutzers.
# So bleibt die Darstellung am echten Monitor des Servers unverändert.
profile="$dir/dconf-profile"
printf 'user-db:terminaler\nuser-db:user\n' > "$profile"
cat > "$dir/scale.sh" <<'SCALE'
command -v gsettings >/dev/null 2>&1 || exit 0
export LC_ALL=C
ui=org.cinnamon.desktop.interface
normal() { env -u DCONF_PROFILE gsettings get "$1" "$2" 2>/dev/null | sed 's/^uint32 //'; }
text=$(normal $ui text-scaling-factor)
[ -n "$text" ] || exit 0
cursor=$(normal $ui cursor-size)
panels=$(normal org.cinnamon panels-height)
export DCONF_PROFILE="$1"
state=$(dirname "$1")

# Einmalig: keine Bildschirmsperre. Der Desktop ist nur nach der SSH-Anmeldung erreichbar; sonst stünde man
# nach 15 Minuten Pause jedes Mal vor einer Passwortabfrage. Wer möchte, schaltet sie dort wieder ein.
if [ ! -e "$state/defaults-1" ]; then
  gsettings set org.cinnamon.desktop.session idle-delay 0
  gsettings set org.cinnamon.desktop.screensaver lock-enabled false
  : > "$state/defaults-1"
fi

# Einmalig: abschalten, was nur schön aussieht, aber Server, Leitung und Akku kostet. Wer möchte, schaltet es in
# den Einstellungen des Desktops wieder ein. Cinnamons eigene Fenstereffekte sind in der 2D-Sitzung schon aus;
# schaltet man sie UND den blinkenden Cursor zusätzlich ab, hängt Cinnamon 6.0 in einer Schleife (35 % eines Kerns).
if [ ! -e "$state/defaults-2" ]; then
  gsettings set $ui enable-animations false
  : > "$state/defaults-2"
fi

# Kein Hintergrundbild. Bei jedem Öffnen, weil manche Programme das Bild von sich aus wieder einstellen.
gsettings set org.cinnamon.desktop.background.slideshow slideshow-enabled false
gsettings set org.cinnamon.desktop.background picture-options none
# Manche Cinnamon-Versionen zeichnen das Bild trotzdem kurz: dann eben ein schwarzes (1 Pixel) statt des Fotos
printf '\211PNG\r\n\032\n\000\000\000\rIHDR\000\000\000\001\000\000\000\001\010\000\000\000\000:~\233U\000\000\000\nIDATx\234c`\000\000\000\002\000\001H\257\244q\000\000\000\000IEND\256B`\202' > "$state/schwarz.png"
gsettings set org.cinnamon.desktop.background picture-uri "file://$state/schwarz.png"
gsettings set org.cinnamon.desktop.background color-shading-type solid
gsettings set org.cinnamon.desktop.background primary-color '#000000'

# Nur bei Änderungen eingreifen, damit eigene Anpassungen im Desktop erhalten bleiben
wanted="$2 $text $cursor $panels"
[ "$wanted" = "$(cat "$state/scale" 2>/dev/null)" ] && exit 0
before=$(sed 's/ .*//' "$state/scale" 2>/dev/null)
# Ab 200 % verdoppelt Cinnamon alles (auch Symbole), den Rest übernimmt die Schriftgröße
whole=1; [ "$2" -ge 200 ] && whole=2
rest=$(awk "BEGIN { print $2 / 100 / $whole }")
gsettings set $ui scaling-factor "$whole"
gsettings set $ui text-scaling-factor "$(awk "BEGIN { printf \"%.3f\", ${text:-1} * $rest }")"
gsettings set $ui cursor-size "$(awk "BEGIN { printf \"%d\", ${cursor:-24} * $rest + 0.5 }")"
heights=$(printf '%s' "$panels" | tr -d "[]' " | awk -v f="$rest" -F, '{
  for (i = 1; i <= NF; i++) { n = split($i, p, ":"); if (n == 2) out = out (out ? ", " : "") sprintf("'"'"'%s:%d'"'"'", p[1], p[2] * f + 0.5) }
  if (out) print "[" out "]" }')
[ -n "$heights" ] && gsettings set org.cinnamon panels-height "$heights"
printf '%s\n' "$wanted" > "$state/scale"
# Die Verdopplung übernimmt Cinnamon nur beim Laden, sonst würde alles winzig (z. B. vom PC ans Handy gewechselt).
# Neu laden dauert wenige Sekunden, geöffnete Programme bleiben dabei offen.
was=1; [ "${before:-100}" -ge 200 ] && was=2
if [ "$3" = live ] && [ "$was" != "$whole" ] && command -v gdbus >/dev/null 2>&1; then
  gdbus call --session --timeout 5 --dest org.Cinnamon --object-path /org/Cinnamon --method org.Cinnamon.RestartCinnamon false
fi
exit 0
SCALE

# Kein Hintergrundbild, egal welches Programm es malt oder wieder einstellt: Cinnamon blendet die ganze Ebene aus,
# ebenso fremde Fenster, die als Hintergrund dienen (animierte Hintergründe). Die Symbole von Nemo bleiben.
# Die Ebene bleibt danach aus, auch wenn Cinnamon sie selbst wieder einblenden will. Mehrmals, falls es neu lädt.
cat > "$dir/background.sh" <<'BACKGROUND'
command -v gdbus >/dev/null 2>&1 || exit 0
code='let layer = global.background_actor;
let foreign = (a) => a.meta_window
  && a.meta_window.get_window_type() === imports.gi.Meta.WindowType.DESKTOP
  && !/nemo/i.test(a.meta_window.get_wm_class() || "");
if (!global._terminalerBackground) {
  global._terminalerBackground = true;
  layer.connect("notify::visible", () => { if (layer.visible) layer.hide(); });
  global.window_manager.connect("map", (wm, a) => {
    imports.mainloop.idle_add(() => { if (foreign(a)) a.hide(); return false; });
  });
}
// Schwarze Fläche direkt über der Bildebene: Nur ausblenden reicht nicht überall, beim Bewegen von Fenstern
// konnten sonst alte Bildreste wieder auftauchen.
if (!global._terminalerCover) {
  const Clutter = imports.gi.Clutter;
  let cover = new Clutter.Actor({ background_color: Clutter.Color.from_string("#000000ff")[1], reactive: false });
  cover.add_constraint(new Clutter.BindConstraint({ source: global.stage, coordinate: Clutter.BindCoordinate.SIZE }));
  layer.get_parent().insert_child_above(cover, layer);
  global._terminalerCover = cover;
}
layer.hide();
global.stage.queue_redraw();
let found = global.get_window_actors().filter(foreign);
found.forEach((a) => a.hide());
found.map((a) => a.meta_window.get_wm_class()).join()'
hide() {
  gdbus call --session --timeout 5 --dest org.Cinnamon --object-path /org/Cinnamon --method org.Cinnamon.Eval "$code" 2>/dev/null \
    | grep -q '^(true'
}
# Beim Start so früh wie möglich, damit das Bild gar nicht erst zu sehen ist
i=0
until hide; do
  i=$((i + 1)); [ "$i" -ge "${2:-1}" ] && break
  sleep 0.1
done
: > "$(dirname "$0")/background-off"
i=1
while [ "$i" -lt "${1:-1}" ]; do
  sleep 2
  hide
  i=$((i + 1))
  # Kurze Diagnose, falls auf einer Cinnamon-Version doch noch ein Bild erscheint
  if [ "$i" = 4 ]; then
    {
      cinnamon --version
      gsettings list-recursively org.cinnamon.desktop.background
      gdbus call --session --timeout 5 --dest org.Cinnamon --object-path /org/Cinnamon --method org.Cinnamon.Eval '
        let tree = (a, d) => (d > 2) ? "" : a.get_children().map((c) => " ".repeat(d) + c + " sichtbar=" + c.visible
          + (c.meta_window ? " Fenster=" + c.meta_window.get_wm_class() + "/" + c.meta_window.get_window_type() : "")
          + ";" + tree(c, d + 1)).join("");
        "Schutz=" + !!global._terminalerCover + ";" + tree(global.background_actor.get_parent(), 0)'
      ps -u "$(id -u)" -o comm= | sort -u | tr '\n' ' '
    } > "$(dirname "$0")/hintergrund.txt" 2>&1
  fi
done
exit 0
BACKGROUND

if running; then
  if [ -s "$dir/bus" ]; then
    DBUS_SESSION_BUS_ADDRESS=$(cat "$dir/bus") sh "$dir/scale.sh" "$profile" "$scale" live >>"$log" 2>&1 9>&-
    export DBUS_SESSION_BUS_ADDRESS
    DBUS_SESSION_BUS_ADDRESS=$(cat "$dir/bus")
    sh "$dir/background.sh" 9>&-
    setsid sh "$dir/background.sh" 8 9>&- </dev/null >/dev/null 2>&1 & # falls Cinnamon gerade neu lädt
    pkill -CONT -u "$(id -u)" -x csd-background # von Version 1.2.1 angehalten
  fi
  say ready "$sock"
fi
[ "$action" = scale ] && say stopped "" # nur anpassen, nichts neu starten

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

end_session
rm -f "$sock" "$dir/display" "$dir/bus" "$dir/background-off" "$auth"
: > "$log"
cookie=$(mcookie)
# Über die Eingabe statt als Argument: Argumente kann jeder Benutzer des Servers in der Prozessliste lesen
add_cookie() { printf 'add %s . %s\n' "$(uname -n)/unix:$1" "$cookie" | xauth -q -f "$auth" source - >/dev/null 2>&1; }
add_cookie 0

# MATE und Xfce kennen die Cinnamon-Vergrößerung nicht, richten ihre Schrift aber nach der Auflösung des Bildschirms
dpi=96; [ "$name" != X-Cinnamon ] && dpi=$((96 * scale / 100))

# FrameRate 120 statt 60: Änderungen warten kürzer auf den nächsten Takt (gemessen 5-7 ms schneller, gleiche Last)
# Eigener Prozess-Verbund (setsid), damit der Desktop das Trennen der SSH-Verbindung überlebt
setsid Xtigervnc -displayfd 3 -rfbport -1 -rfbunixpath "$sock" -rfbunixmode 0600 -SecurityTypes None \
  -auth "$auth" -nolisten tcp -geometry "$size" -dpi "$dpi" -depth 24 -desktop Terminaler -AlwaysShared -FrameRate 120 \
  3>"$dir/display" 9>&- </dev/null >>"$log" 2>&1 &
vncpid=$!

i=0
while [ ! -s "$dir/display" ] || [ ! -S "$sock" ]; do
  i=$((i + 1))
  if [ "$i" -gt 100 ] || ! kill -0 "$vncpid" 2>/dev/null; then
    kill "$vncpid" 2>/dev/null
    say failed "$(tail -n 3 "$log" | tr '\n' ' ')"
  fi
  sleep 0.1
done
echo "$vncpid" > "$pidfile"
num=$(cat "$dir/display")
add_cookie "$num"

unset WAYLAND_DISPLAY DBUS_SESSION_BUS_ADDRESS SESSION_MANAGER
export DISPLAY=":$num" XAUTHORITY="$auth" XDG_SESSION_TYPE=x11 GDK_BACKEND=x11 \
  XDG_CURRENT_DESKTOP="$name" XDG_SESSION_DESKTOP="$short" DESKTOP_SESSION="$short" \
  LIBGL_ALWAYS_SOFTWARE=1 DCONF_PROFILE="$profile"
# Das Hilfsprogramm, das Hintergrundbilder zeichnet, gar nicht erst starten (spart Arbeitsspeicher):
# gleichnamige Autostart-Datei in einem vorrangigen Ordner
mkdir -p "$dir/xdg/autostart"
printf '[Desktop Entry]\nType=Application\nName=Hintergrundbild\nExec=true\nHidden=true\n' \
  > "$dir/xdg/autostart/cinnamon-settings-daemon-background.desktop"
export XDG_CONFIG_DIRS="$dir/xdg:${XDG_CONFIG_DIRS:-/etc/xdg}"
# Xfce hat einen festen Schriftwert. Als gesperrte Vorgabe gilt unserer nur hier, die Einstellungen bleiben unberührt.
if [ "$name" = XFCE ]; then
  mkdir -p "$dir/xdg/xfce4/xfconf/xfce-perchannel-xml"
  printf '<channel name="xsettings" version="1.0"><property name="Xft" type="empty"><property name="DPI" type="int" value="%s" locked="*"/></property></channel>\n' \
    "$dpi" > "$dir/xdg/xfce4/xfconf/xfce-perchannel-xml/xsettings.xml"
fi
cd "$HOME" || exit 1
umask "$user_umask"

# Eigener Nachrichten-Bus: So stört dieser Desktop eine Anmeldung direkt am Server nicht.
# Sitzung und Bildschirm gehören zusammen: Endet eines (z. B. durch Abmelden), wird auch das andere beendet,
# samt allen Hilfsprogrammen der Sitzung (kill 0 = die eigene, durch setsid angelegte Prozessgruppe).
setsid sh -c '
  echo $$ > "$3/session.pid"
  dbus-run-session -- sh -c "
    printf %s \"\$DBUS_SESSION_BUS_ADDRESS\" > \"\$1/bus\"
    sh \"\$1/scale.sh\" \"\$1/dconf-profile\" \"\$2\"
    sh \"\$1/background.sh\" 20 150 &
    exec \"\$3\"" sh "$3" "$4" "$1" &
  session=$!
  while kill -0 "$2" 2>/dev/null && kill -0 "$session" 2>/dev/null; do
    sleep 2
    # Programme schreiben ihre Meldungen hierher: bei 5 MB leeren, damit die Datei nicht endlos wächst
    [ -n "$(find "$3/desktop.log" -size +5120k 2>/dev/null)" ] && : > "$3/desktop.log"
  done
  kill "$2" 2>/dev/null
  trap "" TERM
  kill -TERM 0
  sleep 2
  kill -KILL 0
' sh "$session" "$vncpid" "$dir" "$scale" 9>&- </dev/null >>"$log" 2>&1 &

# Erst melden, wenn der Hintergrund aus ist (höchstens 8 s): Bis dahin zeigt Terminaler seine Ladeanzeige.
if [ "$name" = X-Cinnamon ]; then
  i=0
  while [ ! -e "$dir/background-off" ] && [ "$i" -lt 80 ] && kill -0 "$vncpid" 2>/dev/null; do
    i=$((i + 1)); sleep 0.1
  done
fi
say started "$sock"
