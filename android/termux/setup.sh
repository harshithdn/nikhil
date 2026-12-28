# Sets up Nikhil's brain on the phone: Ubuntu inside Termux, with Anthropic's own Claude Code.
U=http://127.0.0.1:8766
say(){ echo "== $*"; curl -s -o /dev/null "$U/log?$(echo "$*" | tr ' ' '_')"; }
say start; yes | pkg update >/dev/null 2>&1; yes | pkg install proot-distro curl >$HOME/pkg.log 2>&1 || say pkg failed $(tail -c 200 $HOME/pkg.log | tr -c 'a-zA-Z0-9.' '_')
say proot $(proot-distro --version 2>&1 | tr -dc 'a-zA-Z0-9.' | tail -c 40)
proot-distro install ubuntu >$HOME/ubuntu.log 2>&1; say ubuntu $? $(tail -c 200 $HOME/ubuntu.log | tr -c 'a-zA-Z0-9.' '_')
proot-distro login ubuntu -- bash -c 'export DEBIAN_FRONTEND=noninteractive; apt-get update -qq && apt-get install -y -qq curl ca-certificates python3 ripgrep >/dev/null 2>&1; curl -fsSL https://claude.ai/install.sh | bash; ln -sf /root/.local/bin/claude /usr/local/bin/claude; mkdir -p /root/nikhil; cd /root/nikhil; curl -s http://127.0.0.1:8766/brain.py -o brain.py; (umask 077; curl -s http://127.0.0.1:8766/token -o /root/.nikhil_token)' >$HOME/claude.log 2>&1
say claude $(proot-distro login ubuntu -- claude --version 2>&1 | tr -dc 'a-zA-Z0-9.' | tail -c 60)
curl -s $U/nikhil.sh -o $HOME/nikhil.sh
say done
