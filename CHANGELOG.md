# Changelog

## 3.3.0 (in progress)
- When the connection drops, the TV's search says so and offers «Reintentar» instead of «No encontré nada». The phone's channel page offers it too.
- «Suscribirme» is also on the channel's own page, on the phone and on the TV.
- Search inside a channel: the magnifier on its page shows only that channel's videos, on the phone and on the TV. Those searches aren't kept in «Recientes».
- Lists found on a channel's page now open.
- Lists have «Seguir», which picks up where you left off (or «Desde el principio»), and «Mezclar», which plays them in another order without changing the list. Long lists: the first 200 videos.

## 3.2.0 — 2027-01-02
- Subtitles your way, on the phone and on the TV: three sizes, with or without a background, lower or higher, with a live sample in Settings. Each device keeps its own.
- «Volumen estable» has the same name everywhere, is also in the TV player's options, and is hidden on devices that can't do it.
- Hold a video and choose «No me interesa» or «No recomendar este canal»: it leaves Home and what comes next, with «Deshacer». Search, the channel itself and your subscriptions still show it. YouTube isn't told. Settings → Personalización lists what you hid, to bring it back.
- Group your channels («Noticias», «Juegos»…) on the phone and use the groups as filters in Subscriptions, on both devices.
- Accounts without a user can be saved to a file and brought back: history, channels, lists, groups and hidden items. The code never goes in the file. Bringing one back only adds; nothing you have is deleted.
- Type on the phone and search on the TV, from Buscar or from the remote. Voice search on the TV too, when it has dictation.
- «Quitar del historial» in a video's menu, for accounts without a user, with «Deshacer». It leaves your other device too, and Home stops learning from it. Update both: an older version shows it as a card without a name.
- What you add to the queue survives closing the app: next time it offers to go on, and nothing plays by itself. Each account has its own, for a week.
- Recent searches belong to each account: nobody else sees them, and they go away with the account. The ones you already had stay with the account in use.
- Update the phone and the TV together: an older version doesn't sync groups or hidden items.
- Not tried yet on a real TV, only on a virtual one: subtitles, groups, hidden items and recent searches per account. Groups with a YouTube account weren't tried on a real phone after their last fix.
- AI (off by default): it can also change subtitles and stable volume, hide or forgive a video or channel, and add or remove a channel from a group. Never with a locked account.
- New animations on the phone: channels, lists and settings grow from the card you tapped, with the page behind stepping back; going back with your finger returns the page to its card. Tabs slide one after the other, sheets bend their handle and bounce, and big titles shrink into the bar.
- Send a video to the TV while another app is open there: Mochi Tube comes to the front with the video (it needs Android's «Display over other apps» permission; you can turn it off). Pressing play on the phone brings a paused video back too.
- Sending music to a sleeping TV now turns the screen on, the same way videos do.
- If Mochi Tube stops being on the TV's screen for a minute, the phone lets go of it, so the next video you open plays on the phone.
- The TV button only shows up once you have connected a TV.
- While a page loads, it shows the shape of what's coming instead of an empty screen with a spinner. Channel names are no longer repeated as @user.
- Update the phone and the TV together: an older phone app doesn't know that the TV can now answer while it sleeps.
- Accounts without a YouTube user, on the phone and on the TV: each one keeps its own history, channels and «Ver más tarde» on that device only, and Home learns from what it watches. They can read comments and see likes; commenting and liking need a YouTube account. Switch between them and your YouTube account from «Tú», without signing out.
- TV: what the remote is on now grows and glows instead of showing a ring. The cover blends into the greeting, and left and right slide to another idea. Slightly bigger video cards, tighter screen margins, and a top menu with icons only (the section you're in keeps its name).
- Forgetting an account's code no longer lets anyone delete it on the spot: it takes a day, and entering the code cancels it.
- Create a list from «Tú», see all your lists at once, and take a video out of a list from its menu. Each account without a user counts its own watch time. Copying from YouTube says when something was too long to bring whole.
- «¿Quién va a ver?»: a floating window with everyone's picture, the same on the phone and the TV. Each account without a user can have one of twelve drawings made for Mochi Tube, or a photo from your gallery.
- Any account, also a YouTube one, can have a 4-digit code. After five wrong tries it makes you wait.
- Accounts without a user can have their own lists, and can bring a copy of the channels, lists and history of a YouTube account (nothing changes on YouTube).
- The same account on the phone and the TV: both show a number, you confirm on both, and from then on what you watch, your channels, your lists and your picture stay up to date, directly over your Wi-Fi.
- The player shows when the video was uploaded, with the time; if it was in the last 24 hours, just the time. Live streams show when they started.
- Comments can now be read on the TV too.
- More live streams open: some only give their video to Android phones and others only to iPhones, so the app now asks both ways.

## 3.1.0 — released as part of 3.2.0
- On the TV: Mochi Tube can now receive music from Mochy Music on your phone, so you don't need Mochy Music installed on the TV. The TV shows up as a device in your phone's Mochy Music: send songs, play next, queue, shuffle, repeat, volume, sleep timer and files from the phone. If you ask for the video there, the TV finds the official music video and plays it muted over the song, with the lyrics on top. What you hear is always the album version, and the video follows it, even when it has an intro or a scene in the middle.
- A music screen for the TV: big cover, colors from the album, the queue with the remote, and lyrics that fill in word by word as they're sung, with lines that flow one after another (from Better Lyrics and LrcLib; when only the line is timed, the words are estimated). Up shows who sings: photo, story, release date, genre and credits. Going back keeps the music playing.
- On the TV, a YouTube Music link now opens as music, with its lyrics and similar songs after it, instead of as a video.
- When the music you sent ends, what follows is YouTube Music's own radio for that song, with artist, album and cover.
- Turning the TV off always stops the music, even if you had left Mochi Tube.
- The heart on the TV only adds to your phone's favorites, and tells you if your phone couldn't be reached.
- The TV can keep listening with the app closed (you can turn it off). It only talks to phones you connected, only at home, and never copies your library or your account.
- The TV's Settings now fit on one screen, four cards per row.
- Videos that got stuck loading: when a YouTube server stops sending the video, or sends it far too slowly, the app now moves to another one instead of insisting. The TV also keeps more video loaded ahead.
- Updated to SmartTube's 33.07s engine.
- When the sound goes on but the picture freezes (it happens on some TVs with 4K), the app notices within seconds, restarts the picture where it was and goes on in 1080p.
- Live streams that don't allow rewinding work again (they said «hasn't started yet» while they were live).
- Fixed: when the internet dropped on the TV, the message said «tap».

## 3.0.0 — 2026-12-28
- The same app now also installs on Android TV and TV boxes, including 32-bit ones, and shows up in the TV's menu.
- A whole new interface for the TV, made for the remote: Home, Subscriptions, Search, You and Settings, plus its own player (OK pauses, left/right skips, up shows chapters, down shows options and what's next).
- The TV now looks and feels like Mochi Play: a greeting, a big cover with its color fading down, «Seguir viendo» with the minutes left, your channels in circles, colorful categories in Search, and Settings as cards.
- Connect your phone and your TV once (same number on both screens), then «Ver en la tele» sends the video from the minute you're at and your phone becomes the remote: pause, skip, next, volume, queue, and bring it back.
- Settings on the phone got the same look as on the TV: a search box, recommendations and cards with colored shapes, and pages made of rounded blocks. Nothing was removed.
- Shorts are now the ones YouTube recommends for you and never run out (before, they came only from your subscriptions). Ads are skipped, and coming back shows new ones instead of the same.
- The Shorts you watch (for 3 seconds or more) are saved to your YouTube history, so its recommendations learn from them.
- Home keeps loading as you scroll, and you can pull down to refresh it.
- On the TV, «Recomendados» keeps loading as you move right, and Home has a Shorts row: down goes to the next one, up to the previous one, with no end.
- On the TV, the player's controls are smaller and cover much less of the video. Going down opens rows of recommendations: what's next, more from the same channel and «Recomendados», with the video still playing.
- On the phone, «A continuación» no longer ends: after the last suggestion come your recommendations, loading as you scroll.
- The TV's Home also refreshes when you come back after 30 minutes, like on the phone.
- Option menus are more compact, on the phone and on the TV. Nothing was removed.
- Smart notifications on the phone (off by default): new videos from your subscriptions, except the channels with the bell off in your YouTube. The channels you watch the most notify right away (up to 5 a day), the rest come together in a daily summary, and nothing arrives at night or while you're watching. The ones that come right away have «En la tele», «Más tarde» and «Menos». What it learns stays on the phone.
- Videos that YouTube only delivers in its newer format (SABR) now play in full quality instead of 360p, on the phone and on the TV. If that format ever fails, the video goes on the old way from the same minute. You can turn it off in Settings.
- While a video is being sent to the TV, an ✕ on the bar cancels it.
- Fixed: sending a video to a TV that was off. The app now turns the screen on by itself (some TVs ignore the wake key), and if the TV can't be woken up the video waits (up to 10 minutes) and starts when you turn it on. Cancelling on the phone also cancels it on a sleeping TV.
- Fixed on the TV: 4K vertical Shorts no longer trip the TV's video decoder, and the time bar no longer stays at 0:00 after moving to another video.
- Fixed: picking a suggestion in Search leaves the cursor at the end of the text, not in the middle.
- Fixed: the «Guardar» button under a video no longer gets cut off on normal-size phones.
- Optional second step: let your phone turn the TV on and open the video, using the remote control that Android TV already has.
- Optional, off by default: let your AI assistants see what's playing, pause, skip, queue videos and send them to the TV (only if you have Mochi Puente). They can't touch your account.
- Sign in on the TV with a code or by pointing your phone at the QR.
- Autoplay now also moves on to the next video with the screen off or the app in the background.
- Pausing while a video is still loading is respected, and «Reintentar» goes back to the minute you were at.
- On a TV, leaving the app always pauses the video.
- Other apps can no longer change tabs or search inside Mochi Tube through a hidden test shortcut.

## 2.1.0 — released as part of 3.0.0
- A Shorts link (youtube.com/shorts/…) now opens in the Shorts tab, like YouTube, instead of the regular player.
- Vertical videos get a taller player (up to 60 % of the screen) so they're not shrunk inside a 16:9 box.
- Live streams: new «Latencia del directo» setting (Low / Normal / High). Low (the default) jumps close to live when the stream opens and then holds the distance with its own speed control (ExoPlayer's kept drifting back to 13–17 s): about 10 s on normal streams (was ~19 s), less on low-latency ones, always keeping enough buffer not to stall; High stays ~30 s behind with all of it buffered.
- Live streams: Twitch-style stats box (latency to the streamer, buffer, target, speed, quality, connection, dropped frames). Turn it on in the ⚙ menu or by long-pressing «EN VIVO».
- Live chat for live streams (read-only): a «Chat en vivo» card under the video with the latest message; the chat button (in the player and in full screen) opens it below the video, or on the side in full screen. Shows Super Chats, moderators, members and YouTube notices. Writing in the chat isn't possible with the linked account (YouTube only allows it from a web sign-in).
- Write comments on videos and Shorts (and try replying to comments) from the comments sheet; Shorts get a «Comentar» button.
- Fixed: swiping the mini player up now follows your finger and opens reliably (it often fell back down).
- Fixed: in full screen, pulling down from the top edge to open the notifications no longer exits full screen; the same for the bottom edge.

## 2.0.0 — 2026-12-17
- **New package `com.mochi.tube` and new signing key «mochi»** (shared by all Mochi Apps; the old key was exposed).
  Android treats it as a new app: install it fresh and link your YouTube account again. Settings start from zero.
- New «Control por gestos» section (in Settings and in the video menu): turn brightness/volume and swipe-to-seek on or off separately.
- With «Versiones de prueba» on, the app checks for a new test build every time it opens and tells you.
- Fixed: opening another video (or swiping Shorts fast) while one was loading could bring back the previous video.
- Fixed: switching tabs while Home, a list or Shorts was loading no longer leaves them stuck on «YouTube no responde».
- Fixed: a dropped connection now shows «Reintentar» in Library, sections, the channel tab, «Del canal» and «Similares», instead of looking empty.
- Fixed: Shorts no longer stop loading for good after a dropped connection.
- Fixed: comments from the previous video no longer show up on the new one.
- Fixed: the updater no longer gets stuck on «Revisando…» or «Bajando…» if you leave Settings; the download keeps going.
- Fixed: changing the system text size no longer resets the screen or reopens a video from a link.
- Fixed: in the floating window (PiP), the next video now starts on its own.
- Fixed: reopening the video that's already playing no longer turns «Repetir» off.
- Shorts tell you when a like couldn't be saved.
- The nightly engine update now publishes a test build only; it never releases an official version by itself.

## 1.0.0 — 2026-12-17
- First official release.
- Shorts shelves in Recommended.
- Option to turn off the brightness and volume gestures in the player.
