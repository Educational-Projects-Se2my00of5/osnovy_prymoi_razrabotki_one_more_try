#!/usr/bin/env bash
# Настройка VPS под 1 ГБ RAM и медленный HDD. Запускать на сервере от root.
# Без этих настроек ядро вытесняет память JVM в swap на HDD, и первые запросы
# после простоя висят десятками секунд (nginx отдаёт 504).
set -euo pipefail

# Память JVM не должна уходить в swap, пока есть файловый кэш.
# Файл сортируется после провайдерских настроек (например, 99-vps.conf) и перекрывает их.
cat > /etc/sysctl.d/zz-bugtracker.conf <<'EOF'
vm.swappiness = 1
EOF

# Случайное чтение 4 КБ на этом диске стоит ~100 мс, поэтому 8 МБ readahead
# только засоряют page cache при загрузке классов JVM. 256 КБ достаточно.
cat > /etc/udev/rules.d/99-bugtracker-io.rules <<'EOF'
ACTION=="add|change", SUBSYSTEM=="block", ENV{DEVTYPE}=="disk", ATTR{queue/rotational}=="1", ATTR{queue/read_ahead_kb}="256"
EOF

sysctl --system >/dev/null
udevadm control --reload-rules
udevadm trigger --subsystem-match=block --action=change

echo "swappiness=$(cat /proc/sys/vm/swappiness)"
for dev in /sys/block/vd* /sys/block/sd*; do
    [ -e "$dev/queue/read_ahead_kb" ] || continue
    echo "$(basename "$dev"): read_ahead_kb=$(cat "$dev/queue/read_ahead_kb") rotational=$(cat "$dev/queue/rotational")"
done
