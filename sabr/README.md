# SABR reader

Plays the videos YouTube only delivers in its newer format (SABR/UMP).

It comes from [SmartTube](https://github.com/yuliskov/SmartTube) 32.99 (`exoplayer-amzn-2.10.6/library/sabr`, MIT, see
`LICENSE-SmartTube`), which builds on Google's ExoPlayer DASH module (Apache 2.0, see `LICENSE-ExoPlayer`). Changes made here:

- Moved from ExoPlayer 2.10 to Media3 1.8 and to the package `com.mochi.sabr`.
- The MP4 and WebM adapters wrap Media3's extractors instead of extending them.
- What YouTube needs to recognize a format (its last-modified time, DRC) travels in `SabrFormatMetadata`.
- Its log never carries addresses, cookies or tokens, nor the messages of the errors.
- Requests and redirects only go to `https` addresses of `googlevideo.com`, and control parts have a size limit.
- `src/main/generado` holds the classes generated from `src/main/proto-fuente` with `protoc --java_out=lite` (36.2).
