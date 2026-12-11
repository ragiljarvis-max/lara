# Lara

**Lara** is a V2Ray client for Android. It is a **fork of [v2rayNG](https://github.com/2dust/v2rayNG)**, supporting the [Xray core](https://github.com/XTLS/Xray-core) and [v2fly core](https://github.com/v2fly/v2ray-core).

[![Upstream: v2rayNG](https://img.shields.io/badge/fork%20of-v2rayNG-blue)](https://github.com/2dust/v2rayNG)
[![API](https://img.shields.io/badge/API-24%2B-yellow.svg?style=flat)](https://developer.android.com/about/versions/lollipop)
[![License](https://img.shields.io/badge/license-GPL--3.0-green.svg)](LICENSE)

---

## About this fork

Lara started as a fork of the excellent [v2rayNG](https://github.com/2dust/v2rayNG) by [2dust](https://github.com/2dust) and its contributors. All credit for the original client goes to them.

This fork keeps the upstream git history and applies a focused set of changes on top:

- **Collapsible user-defined groups** — organize server cards into your own groups (up to **10 levels** of nested sub-groups), all collapsed by default, with cards staying clearly visible at each level.
- **Per-group Ping All** — test every server in a group at once.
- **Group management** — create / rename / delete groups, move or clone servers between groups, reorder cards within a group. Deleting a group never deletes its servers.
- **Protocol filter** on the config page.
- **Per-config expiry label** — set an optional expiry date on a config (warning label only; never auto-deletes, no background job).
- **English-only** UI (translations removed).
- **arm64-only** builds (`arm64-v8a`).

### Upstream

- **Upstream repository:** https://github.com/2dust/v2rayNG
- **Upstream author:** [2dust](https://github.com/2dust)

If you want the full-featured, widely-tested client, use upstream v2rayNG. Lara is a personal fork focused on the changes above.

---

## Package

- Application ID: `net.ragiljarvis.lara` (fdroid flavor: `net.ragiljarvis.lara.fdroid`)

---

## Development

The Android project lives under the `V2rayNG/` folder and can be opened directly in Android Studio or built with the Gradle wrapper.

- The V2Ray/Xray core inside the `.aar` is compiled from the Go project [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite). See the guides for [Go Mobile](https://github.com/golang/go/wiki/Mobile) and [Makefiles for Go Developers](https://tutorialedge.net/golang/makefiles-for-go-developers/).
- geoip.dat / geosite.dat live in `Android/data/net.ragiljarvis.lara/files/assets` (path may differ per device). Enhanced rule sets: [v2ray-rules-dat](https://github.com/Loyalsoldier/v2ray-rules-dat).

---

## License

Lara inherits the license of upstream v2rayNG — **GPL-3.0**. See [LICENSE](LICENSE).
