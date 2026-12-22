# Bento Picks

Standalone **Bento Picks** add-on for [Bento-For-You](../../README.md): brings live OTT recommendations ("For You" & Like/Pass rating) as a [module card](../../docs/modules.md) (`Bento Picks`) so it works both when using classic themes (`"bento_home": false`) or alongside the Bento Home launcher.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | Fetches live OTT catalog picks and deep links from JustWatch GraphQL. |

## Build and install

```bash
cd addons/bento-for-you && ./gradlew assembleRelease
TV_HOST=<tv ip> ../../tools/venv/bin/python -I ../../tools/tv.py --push app/build/outputs/apk/release/app-release.apk /data/local/tmp/addon.apk
TV_HOST=<tv ip> ../../tools/venv/bin/python -I ../../tools/tv.py 'pm install -r /data/local/tmp/addon.apk; rm -f /data/local/tmp/addon.apk'
```
