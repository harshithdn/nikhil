# Signs Claude Code in with the user's own subscription. The browser reports back by itself, so there is no code to copy.
H=/data/data/com.termux/files/home; L=http://127.0.0.1:8766/log; cd $H
grep -q nikhil.sh .bashrc 2>/dev/null || echo '[ -f ~/.nikhil_ready ] && [ -z "$NIKHIL" ] && export NIKHIL=1 && bash ~/nikhil.sh' >> .bashrc
command -v termux-wake-lock >/dev/null && termux-wake-lock
proot-distro login ubuntu -- bash -c 'printf "#!/bin/sh\nprintf %%s \"\$1\" > /data/data/com.termux/files/home/login_url\n" > /usr/local/bin/xdg-open; chmod 755 /usr/local/bin/xdg-open' 2>/dev/null
rm -f login_url; clear; echo "Chrome will open. Sign in to Claude there and tap Authorize."; echo "Nothing to copy or type here."; echo
( for i in $(seq 120); do [ -s login_url ] && { sleep 0.3; U=$(cat login_url); rm -f login_url
  R=$(termux-open-url "$U" 2>&1; echo "rc$?"); curl -s -G -o /dev/null --data-urlencode "open=$(echo "$R" | sed 's#http[^ ]*##g' | tail -c 120)" --data-urlencode "u=$U" $L; break; }; sleep 0.5; done ) &
proot-distro login ubuntu -- env BROWSER=/usr/local/bin/xdg-open claude auth login --claudeai
S=$(proot-distro login ubuntu -- claude auth status 2>/dev/null | grep -oE '"(loggedIn|authMethod|subscriptionType|apiProvider)": *[^,}]*' | tr -dc 'a-zA-Z0-9.:_-' )
if echo "$S" | grep -q 'loggedIn:true'; then touch .nikhil_ready; echo "Signed in. Starting Nikhil's brain."; curl -s -o /dev/null "$L?signedin_$S"; NIKHIL=1 bash nikhil.sh
else curl -s -o /dev/null "$L?notsignedin_$S"; echo "Not signed in yet. Type: bash signin.sh"; fi
