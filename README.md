# 2008 Login Screen

A RuneLite plugin that gives the login screen a 2008-style look: custom background art, a parchment-scroll
menu (display name, world, audio volume) and a parchment world switcher with favourites.

- The login art and interface sprites are downloaded once, on first run, from this repo's `assets-v1` release into the plugin's data folder. That is its only network request. If the download fails the default login screen stays.
- The scroll menu sits in separate windows over the login area and only exists on the login screen.
- Choosing "Play now" presses the client's own Play Now button for you, because the scroll covers it.
- Changing world uses `Client.changeWorld` on the login screen. The volume slider sets the client's music and sound volumes.
- Config: choose the background art.

Licensed under the BSD 2-Clause licence (see `LICENSE`).
