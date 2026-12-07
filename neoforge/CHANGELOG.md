# Re-Etched for NeoForge

## 4.3.1-beta.3

- Jukeboxes, album jukeboxes, boomboxes and radios now tell you when SoundCloud offers only protected streams for a track and suggest choosing another recording. Tracks with a supported MP3 or AAC stream still play normally.

## 4.3.1-beta.2

- Re-Etched 4.3.1 now supports NeoForge 21.1.265 and newer 21.1 builds on Minecraft 1.21.1.
- Radio playback now resumes when a delayed game tick lets OpenAL run out of queued audio. This also preserves the final audio of a track before advancing to the next track on an album.

## 4.3.1

- Play Re-Etched 4.3.1 on Minecraft 1.21.1 with NeoForge 21.1.268 and Java 21. Install the same JAR on the client and the dedicated server. Start with a new NeoForge world.
- Etch, label, copy and collect records in album covers. Record local sounds, direct MP3, Ogg Vorbis and PCM WAV files, Bandcamp tracks and albums, or SoundCloud tracks and sets.
- Play records on jukeboxes, album jukeboxes, jukebox minecarts and boomboxes. Tune radios to direct streams, M3U/PLS stations, Bandcamp or SoundCloud. Compatible ICY stations show the current track title.
- Find bards and their village houses, and discover both ways to obtain the Portal Radio from 4.3.1.

### Playback notes

- For live radio, select an MP3 or Ogg Vorbis stream. Direct AAC broadcasts and live HLS playlists remain unsupported, as in 4.3.1.
- SoundCloud MP3 and AAC-LC tracks passed playback tests with local media fixtures. Live SoundCloud playback remains unverified. During the listening session, HTTPS connections to SoundCloud timed out before audio reached the decoder.
