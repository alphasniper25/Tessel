# TESSEL lobby directory · Ubuntu beta setup

Build 72 uses the existing HTTPS address. The game opens its WebSocket at `/tessel`. The app uses `/tessel/lobbies/` to list rooms and resolve a selected room into a relay invite. Players can use both without accounts. Nearby rooms are discovered by the phones and do not use Ubuntu.

## Check the current host

From a local terminal on Ubuntu or your existing SSH session, run:

```sh
sudo ss -ltnp '( sport = :443 or sport = :8873 )'
systemctl is-active tessel-web nginx
```

Check which service **actually terminates HTTPS on port 443**. These instructions assume an existing Nginx HTTPS virtual host serving the game and a free loopback port 8873. If another reverse proxy owns 443, map the same path through that proxy and preserve the existing WebSocket route. If the Python gateway itself owns 443, the new directory needs an agreed HTTPS routing change first. Keep using direct invites in the meantime. No additional public port is required for the Nginx setup.

## Install the directory

Run these commands from the extracted kit directory on the Ubuntu host. This only needs Python 3.8+ and an operator with sudo.

```sh
python3 -B -m unittest -v test_service
sudo install -D -m 0644 service.py /opt/tessel-lobbies/service.py
sudo install -m 0644 tessel-lobbies.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now tessel-lobbies.service
curl --fail-with-body -sS -H 'Content-Type: application/json' -d '{}' http://127.0.0.1:8873/tessel/lobbies/browse
```

An empty directory responds with `{"rooms": []}`. A service restart clears the in-memory list. Waiting hosts publish again automatically.

## Connect the existing HTTPS route

On an existing Nginx virtual host, copy the supplied location snippet:

```sh
sudo install -D -m 0644 nginx-location.conf /etc/nginx/snippets/tessel-lobbies.conf
```

Add the following line **inside the existing TLS server block that answers the game's public IP**. Keep the existing certificate, `/tessel` and `/tessel/health` routes.

```nginx
include /etc/nginx/snippets/tessel-lobbies.conf;
```

```sh
sudo nginx -t && sudo systemctl reload nginx
```

The proxy overwrites `X-Real-IP` with the connecting client's address. Failed codes are limited per source address and room. Only the proxy should be able to reach the directory listener. There is no database, account service or new certificate to provision.

## Verify from a tester network

Use your existing public certificate file with curl. The example uses the Build 72 address. The server operator can supply the public certificate to the test machine.

```sh
curl --fail-with-body -sS --cacert server.crt -H 'Content-Type: application/json' -d '{}' https://193.77.186.236/tessel/lobbies/browse
```

In the existing game source, the operator can also run `python3 server/probe_web.py https://193.77.186.236/tessel --ca-file server.crt` to verify the TLS WebSocket handshake. A successful directory request alone only checks browsing.

1. Install Build 72 on both phones. Put one on Wi-Fi and the other on mobile data. Create a named public Server play room. Search by its name or the host's name, tap Join, ready up and start.
2. Repeat with a private room. Both phones should see the listing. An incorrect six-digit code should leave the guest outside and the host roster unchanged. The correct code, including a leading zero, should admit them. Try the host's direct invite separately and confirm it still asks for the private code.
3. Starting a match or closing a lobby withdraws the listing. A guest refreshes the list every eight seconds. If the host loses its network abruptly, allow up to 45 seconds for expiry plus a browser refresh. Full online rooms disappear on the next host update.
4. Switch both phones to Play nearby, enable the usual Nearby permissions, Bluetooth and Wi-Fi, and repeat the public/private checks. Ubuntu can be offline for that test.

To roll back discovery, remove only the added Nginx include, validate and reload Nginx, then run `sudo systemctl disable --now tessel-lobbies.service`. The gameplay WebSocket has its original configuration.

If requesting help, share the name of the service listening on 443, whether the loopback and external browse checks succeed, and the HTTP status codes. Keep SSH credentials, private keys and live room codes on your own devices.
