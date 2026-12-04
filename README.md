# Re-Etched

> Re-Etched is an unofficial, community-maintained fork of
> [Etched](https://github.com/jacksonhardaway/etched). It is not affiliated
> with or endorsed by Moonflower Studio.

Re-Etched is based on Etched 3.0.4 for Minecraft 1.20.1. It retains Etched's
game content and compatibility identifiers while improving client-side radio,
boombox, and album jukebox playback with bounded, cancellable online audio.

Re-Etched has independent versioning beginning with `4.0.0`. The current project
version is `4.3.1`.

## Minecraft 1.21.1 on NeoForge

Re-Etched 4.3.1 has parallel builds for Forge on Minecraft 1.20.1 and NeoForge
on Minecraft 1.21.1. For the NeoForge build, use NeoForge 21.1.268 and Java 21
and create a world on 1.21.1. Install the same `re-etched-neoforge-1.21.1-4.3.1.jar`
in the client and dedicated server `mods` directories. Both audio decoders are
included in that JAR.

From the repository root, build and check the port with Java 21:

```sh
./gradlew -p neoforge test build runServerReopenSmoke
```

The game JAR is under `neoforge/build/libs/`. Branch CI also stores the JAR
that passed its dedicated-server check as the `re-etched-neoforge-1.21.1` artifact.
To check the installed JAR, its SHA-256, platform metadata and matching NeoForge
changelog together, run `python3 neoforge/scripts/release_preview.py` (Python 3.11+)
after the server check. The preview prints the proposed port tag locally.
The Forge installation, migration and compatibility details below apply to 1.20.1.

### Publishing a NeoForge beta

Push the port branch, then stage a **draft GitHub prerelease** for the tag printed
by the preview. Attach the exact server-tested JAR, use the matching section of
`neoforge/CHANGELOG.md` as its notes, and select the port commit as the target.
Once the JAR has finished uploading, push an annotated tag at that commit with
a `SHA256: <digest>` trailer containing the preview's checksum. The NeoForge
workflow verifies that checksum, uploads the JAR as a Beta file to the Re-Etched
CurseForge project, then publishes the GitHub prerelease.

If tag automation fails before the upload, a corrective commit on the port
branch can request a retry with a `Retry-NeoForge-Beta: <existing tag>` trailer.
The retry uses the existing draft JAR and the tagged changelog. If CurseForge
already returned a file ID, rerun only the failed GitHub publication job.

## Development Lines

The `4.x` branch is the maintenance and Etched 3.0.4 compatibility line. It
accepts security, crash, data-loss, provider, and other targeted fixes without
breaking the existing network, API, registry, or NBT contracts.

The `master` branch is used for current development, including the incompatible
5.x architecture work. Release branches are cut from and merged back into their
target line: `release/4.*` targets `4.x`, while `release/5.*` targets `master`.

## Forge 1.20.1 requirements

| Component | Requirement |
| --- | --- |
| Minecraft | 1.20.1 only |
| Loader | Forge 47.x |
| Recommended Forge | 47.4.10, the build and release target |
| Java | 17 |
| Environment | Client and dedicated server |

Forge releases other than the tested baseline should be considered unverified.
The Forge distribution embeds its MP3 and AAC
decoders, so no separate library mod is required.

## Installation And Migration

1. Back up the world before replacing Etched.
2. Stop Minecraft and the dedicated server.
3. Remove the original Etched JAR and any older Re-Etched JAR.
4. Put `re-etched-4.3.1.jar` in the client and server `mods` directories.
5. Start Minecraft with Java 17 and Forge 47.4.10.

Do not install Etched and Re-Etched in the same Minecraft instance. Both use
the mod ID `etched`, so Forge treats them as duplicate implementations of the
same mod.

Re-Etched preserves the Etched 3.0.4 `etched:play` network channel, protocol
version `3`, packet IDs `0` through `6`, registry namespace, and legacy active
radio `Url` state. A Re-Etched client with an Etched 3.0.4 server, and the
reverse combination, are compatibility targets. No other original Etched
version is claimed compatible.

Existing `Url` values are read by Re-Etched. Re-Etched additionally uses
`StoredUrl` to retain a manually stopped station. Back up before migration and
do not assume that downgrading to the original mod will preserve this new
stopped-state information.

## Radio Sources

The Re-Etched radio accepts absolute HTTP or HTTPS URLs for:

- direct MP3 streams;
- direct Ogg/Vorbis streams;
- M3U and PLS playlists, including relative entries, nested playlists, and
  ordered fallback stations;
- SoundCloud tracks and playlists exposing progressive MP3 or AAC-LC HLS/fMP4;
- Bandcamp tracks and albums containing `mp3-128` audio;
- ICY streams, including bounded `StreamTitle` metadata when supplied.

SoundCloud and Bandcamp integration depends on external service formats and is
best-effort. Service-side changes may break resolution without a Re-Etched
update. Finite provider track lists play in order once and then stop.

The radio screen provides separate Play, Stop, and Close controls. Stopping
retains the entered station, and replaying an already enabled, unchanged URL
does not restart its session.

Re-Etched clients retain the 20 most recently accepted stations separately for
each singleplayer world and multiplayer server. Five entries are visible at a
time in the scrollable radio screen. Selecting an entry fills the URL editor but
does not start playback until Play is pressed. History can be cleared from the
radio screen and is not synchronized to the server. Right-click an entry to
remove just that station from history; left-click still fills the URL editor.

## Disc Playback

Boomboxes and album jukeboxes use the radio transport and independent input
buffers for online discs, with MP3, Ogg/Vorbis, and SoundCloud AAC-LC decoding.
PCM WAV discs remain supported.
SoundCloud discs use the radio's MP3/AAC resolver, including refreshed client IDs
and media URLs. AAC uses the bundled pure Java JAAD decoder.
Etching-table metadata discovery also accepts current application-script URLs
and resolves abbreviated playlist entries.

Existing disc NBT, boombox inventory playback, album-jukebox controls and the
Etched 3.0.4 network protocol are retained. Each device has its own read cursor;
stopping or replacing a disc cancels its pending work. A failed online track
stops rather than repeatedly restarting the album. Toggle playback or select a
track again to retry. Up to eight online disc streams can be active per client,
separately from the radio limit.

Online disc playback uses the same private-network option and destination checks
as radio. Local sound events and third-party download adapters retain their
existing loading paths. Etching-table metadata still uses the server-side
provider path; upgrading only the client cannot fix metadata lookup on an old
server.

## Network Security And Privacy

Radio audio is fetched by each client. Joining a server with configured radios
can therefore cause the client to make outbound requests to third-party hosts,
either directly or through Minecraft's configured proxy.

Re-Etched applies the following controls:

- only syntactically valid absolute HTTP(S) URLs without embedded credentials
  are accepted;
- radio submissions are revalidated by the server after confirming that the
  player still has a valid radio menu open;
- DNS results, redirects, playlist entries, and provider media URLs are
  checked before use;
- private and loopback destinations are disabled by default;
- mixed public/private DNS answers and selected special-purpose destinations are
  rejected;
- the client-only `Allow Private Network Stations` option can enable private
  and loopback destinations, but should only be used with trusted servers;
- requests use Minecraft's configured proxy, explicit timeouts, and bounded
  redirects;
- playlist and provider response bodies, resolution work, streaming buffers,
  worker queues, and reconnect delays are bounded;
- active work is cancelled when playback stops or the world unloads.

Recent-station history is stored locally in
`re-etched/radio-history.json`, with temporary and backup files beside it.
Server and world identifiers are hashed, and station URLs are never written to
logs by the history implementation. The URLs remain plaintext in these local
files because they must be reusable; query parameters may therefore contain
sensitive tokens. Clearing the current history replaces both the primary and
backup data.

Default limits include a 5-second DNS timeout, 10-second connection timeout,
15-second read timeout, five redirects, 256 KiB playlist or provider bodies,
100 aggregate playlist entries, three levels of playlist nesting, and 128
resolution steps.

These controls reduce request-forgery risk but cannot eliminate it. The checked
DNS address cannot be pinned through `HttpURLConnection`, leaving a DNS
rebinding window between validation and connection. A proxy that resolves
hostnames remotely must enforce an equivalent destination policy itself.

## Known Limitations

- SoundCloud HLS support is limited to clear, finite AAC-LC mono/stereo fMP4
  media playlists (160k preferred, 96k if that is the available rendition).
  Encrypted streams, live HLS, master playlists, byte ranges, discontinuities,
  HE-AAC/AAC+, and general direct AAC/HLS URLs are not supported.
- HLS limits: 4096 segments, 6 hours, 512 MiB per track, 1 MiB initialization,
  4 MiB per segment, 60 seconds per segment, and 5 redirects per media request.
  Media requests retain the existing proxy, timeouts, and destination checks.
- Radio inputs are limited to absolute HTTP(S) URLs.
- SoundCloud, Bandcamp, and station availability are outside the project's
  control.
- World migration and downgrade behavior still require caution; keep backups.
- Only Minecraft 1.20.1, Forge, and Java 17 are supported.

Report reproducible problems at the
[Re-Etched issue tracker](https://github.com/oogabooga-dev/re-etched/issues).

## Building

Install JDK 17 and use the checked-in Gradle wrapper:

```bash
./gradlew test
./gradlew build
```

Run the dedicated-server startup smoke check with:

```bash
python3 scripts/server_smoke.py
```

The script temporarily accepts the Minecraft EULA for its isolated smoke world,
waits for Forge to finish starting, shuts the server down, and restores existing
local server configuration files.

The distributable is:

```text
build/libs/re-etched-4.3.1.jar
```

Do not distribute the `-dev.jar` or `-dev-shadow.jar` intermediates.

For tagged GitHub and CurseForge releases, see
[release publishing setup and recovery](RELEASE_PUBLISHING.md).

## Attribution And Licensing

Etched was originally developed by Moonflower Studio. Original credits
retained by the project are:

- Ocelot;
- Jackson;
- Farcr, art;
- AstraZoey, sound design.

Inherited translation contributors identified in project history include
Koha, Ryo TAGAMI, DoltHHaven, CerealConJugo, SimGitHub5, Draacoun,
BardinTheDwarf, unroman, and Yizhouuu.

Re-Etched modifications are maintained by
[oogabooga-dev](https://github.com/oogabooga-dev).

Except where separately identified, the code is distributed under
GPL-3.0-only. The upstream license names Etched's former module resource
directories as reserved; those resources were later consolidated under
`src/main/resources`. Re-Etched conservatively treats inherited resources as
reserved while their status is clarified and does not claim ownership of them.
See [LICENSE](LICENSE) and
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

### Radio stall regression check

`./gradlew runClientSmoke` launches an isolated Forge client at the title screen
without opening a world. A local synthetic MP3 response sends 64 KiB, stalls
for eight seconds, and then resumes. The check plays UI clicks during the stall,
measures client tick/click latency, and stops the radio while input is blocked.
Its result is written to `build/run-client-smoke/radio-stall-result.txt`.
The local-address allowance belongs only to this fixture; production destination
checks are unchanged. Fixture sources and audio are excluded from release JARs.

On Linux with Wayland, use an existing X11/XWayland display and Java 17:

```sh
env -u WAYLAND_DISPLAY XDG_SESSION_TYPE=x11 ALSOFT_DRIVERS=null ./gradlew runClientSmoke --no-daemon --offline
```

`ALSOFT_DRIVERS=null` still exercises OpenAL and the real Minecraft sound
executor; it does not verify audible output on physical speakers.
