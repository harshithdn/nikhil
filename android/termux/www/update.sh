# Puts a new brain.py on the phone; nikhil.sh starts it again by itself.
proot-distro login ubuntu -- bash -c 'cd /root/nikhil && curl -s http://127.0.0.1:8766/brain.py -o new.py && python3 -m py_compile new.py && mv new.py brain.py && echo updated' 2>/dev/null | grep -q updated && R=ok || R=failed
curl -s http://127.0.0.1:8766/nikhil.sh -o ~/nikhil.new && bash -n ~/nikhil.new && mv ~/nikhil.new ~/nikhil.sh; command -v am >/dev/null || R=$R-no-am
pkill -f 'python3 -u brain.py'; curl -s -o /dev/null "http://127.0.0.1:8766/log?update_$R"; exit
