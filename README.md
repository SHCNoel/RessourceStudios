# VoidlineRanks (Fabric 26.3)

Ränge mit Pixel-Abzeichen + Admin-Menü für den Voidline-Minecraft-Server.

## Installieren
1. Unter **Releases** die neueste `VoidlineRanks-Fabric-vX.jar` herunterladen.
2. Zusammen mit der **Fabric API** in den `mods`-Ordner des Servers legen.
3. Server starten → `config/voidlineranks.json` wird erstellt.

## Befehle
- `/rang list`, `/rang info [spieler]`, `/rang set <spieler> <rang>`, `/rang reload`
- `/admin` – Admin-Menü (Kick, Bann, Spielmodus, TP, Heilen, Einfrieren, Rang ändern)

## Abzeichen / Ressourcenpaket
Das Paket wird automatisch an Spieler geschickt. Auf einem gehosteten Server:
`resourcePack.url` in der Config auf einen Download-Link der `VoidlineRanks-Pack.zip` setzen
(liegt auch im Release), **oder** `publicAddress` + offenen Port `8164` benutzen.
