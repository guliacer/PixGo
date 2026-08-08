# ADR-0004: Sony USB Thumbnails via GetPartialObject

## Status

Implemented (2026-07-18)

## Context

USB thumbnail loading for Sony cameras (verified on ILCE-7C / A7C) was slow: the
first grid screen of 12 tiles took ~5.8s, each tile ~360ms. Profiling on real
hardware traced the cost to a per-tile USB reconnect, not to decode or transfer.

The code carried three device assumptions about Sony that had never been verified
on hardware. All three turned out to be wrong:

1. **"Sony does not support MTP GetThumb (0x100A)."** Actually supported: ~100ms,
   returns a valid ~11KB embedded thumbnail. But that thumbnail JPEG carries no EXIF
   orientation tag, so portrait shots render sideways — the orientation lives only in
   the main-image EXIF.
2. **"GetObjectInfo dimensions can determine orientation."** The A7C reports the
   sensor size (6000x4000, always landscape) for every image, portrait or not, so it
   cannot disambiguate orientation.
3. **"Sony does not support GetPartialObject (0x101B)."** Actually supported: a 64KB
   read completes in ~130ms and — critically — leaves the MTP session CLEAN
   (`sessionDirty=false`).

The real root cause: for Sony at offset 0, `readPartialObject` was hard-routed to
`GetObjectPrefix`, which fakes a prefix read by issuing a full `GetObject` and then
abandoning the multi-MB remainder. Abandoning the payload dirties the bulk pipe and
forces a full transport reopen (claim interface + OpenSession + full warm that
re-drains ~1000 object handles) on the next tile — ~360ms of overhead per thumbnail.

## Decision

Route Sony offset-0 partial reads through MTP `GetPartialObject` (0x101B) on the
pooled raw transport, falling back to the legacy object-prefix path only if the
device reports the op unsupported or returns empty.

The 64KB head carries the main-image EXIF (orientation + embedded thumbnail), so the
existing, already-tested `loadExifThumbnailFromPartialRead` renders portrait shots
correctly with no extra orientation lookup.

## Consequences

- Per-tile thumbnail load drops from ~360ms to ~190ms; no per-tile reconnect (the
  pooled transport stays warm — no more `Preparing MTP interface` / dirty-session
  reopen between tiles).
- Portrait orientation is correct (EXIF `orientation=8` read from the main image),
  unlike the GetThumb approach which lost orientation.
- Fallback to the object-prefix path preserves behavior for any Sony-vendor device
  that behaves differently from the A7C.

## Alternatives

1. **Dirty-session light warm** (skip GetObjectHandles on reopen) — rejected: verified
   on ILCE-7C that light warm makes the subsequent GetObjectPrefix fail with "missing
   first response container", cascading into device-lock timeouts. Only 2/12 tiles
   loaded; total time regressed to 30s+. The full warm is a precondition for
   GetObject on Sony, not wasted work.
2. **GetThumb (0x100A)** — fastest (~100ms/tile) but the thumbnail JPEG has no
   orientation tag; portrait shots render sideways and neither GetObjectInfo nor the
   thumbnail bytes can recover orientation cheaply. Rejected for correctness.
