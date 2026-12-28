# Keeps Nikhil's brain running. Started whenever Termux opens.
am start -n com.jarvis.phone/.Back >/dev/null 2>&1 &
command -v termux-wake-lock >/dev/null && termux-wake-lock
curl -s -m 2 -o /dev/null http://127.0.0.1:8765/ && { echo "Nikhil's brain is already running."; exit 0; }
while true; do proot-distro login ubuntu -- bash -c 'cd /root/nikhil && exec python3 -u brain.py'; sleep 3; done
