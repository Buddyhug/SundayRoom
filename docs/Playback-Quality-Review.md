# Playback quality proposal review

## Inputs reviewed

- `work/review/Sunday-Room-Codex/Sunday-Room-Codex.md`
- `work/review/Sunday-Room-Codex/Sunday-Room-playback-tests.xlsx`
- `work/review/Sunday-Room-Codex/playback-plan.pdf`

The Markdown and PDF describe the same diagnostic-first plan. The workbook contains a `Test plan` sheet with eight cases, a 100-row `Run log`, and a formula-driven `Compare` sheet. It has no recorded runs, so its targets are not production results.

## Current SundayRoom alignment

| Proposal area | Current implementation | Assessment |
|---|---|---|
| Player engine | Kotlin Android TV app using Media3 ExoPlayer 1.11.1 in `MainActivity.createPlayer`. | Aligned. Keep Media3 as the Shield engine. |
| Session ownership | One `ExoPlayer` and one persistent content-level `PlayerView` host; route changes move host bounds between card, guide, expanded, and media-player slots. | Strongly aligned with the one-connection requirement. The app now exports prepare, media-item-change, and surface-move counters for field verification. |
| Sources | M3U, Xtream, XMLTV, HLS/DASH Media3 modules, and provider-backed VOD metadata. | Supported. Continuous MPEG-TS and provider-specific behavior must be measured, not assumed. |
| Recovery | Media3 load-error policy, a 12-second buffering watchdog, bounded request gates, opt-in RedZone failover, and a bounded Android playback timeline. | Partial. Recovery timing is now observable; controlled profile measurements remain open. |
| Buffering | `Balanced`, `Steady`, and `Low latency` profiles configure `DefaultLoadControl`. | Good experiment seam. The proposal’s numeric targets must not replace provider/device baselines. |
| Diagnostics | Stream info reports state, buffer reserve, last buffering duration, stall checks, tracks, first-frame and recovery counts; the expanded screen exports a bounded, sanitized timeline that the desktop inspector can summarize. | First-ready/first-frame timing is covered. Frame counters, live offset, byte timing, and measured profile comparisons remain open. |
| Test coverage | Fixture-based Stream Doctor, Playback Inspector, Network Simulator, Regression Runner, and five-cycle physical Shield journey. | Strong contract coverage; controlled bandwidth, decoder, thermal, and long-session measurements remain open. |
| Platforms and screens | Shield/Android TV is current. Apple TV, phones, multiview, and household-screen trials are future scope. | Do not claim Apple AVPlayer or multiview support in this milestone. |

## Recommendations to adopt

1. **Diagnostics before tuning.** Use the completed `DEV-08` bounded playback timeline with monotonic timestamps, attempt IDs, player identity, state transitions, buffer reserve, selected formats, errors, and failover. Keep the report sanitized; never include stream URLs, query strings, usernames, passwords, tokens, or personal identifiers.
2. **Preserve the current lifecycle.** Keep guide browsing, score refresh, artwork, and layout changes out of the player session. Continue cancelling obsolete work with the existing request gates and ignore late callbacks.
3. **Use profiles as an A/B seam.** Compare the current `Balanced` profile with one candidate only after timeline data exists. Measure startup, ready-to-playing time, stall count/duration, live delay where measurable, player prepares, media-item changes, surface moves, failover, and selected quality.
   `prototype/PlaybackQualityComparator.py` now applies the initial gates to two redacted exports, requires distinct profile labels, rejects increases in player prepares, media-item changes, or surface moves, and reports whether the candidate is eligible for manual Shield review; it does not promote a profile.
4. **Separate controlled and field evidence.** Use `NetworkSimulator` for deterministic loss, delay, and stale-response behavior. Use an authorized stream on the Shield for field measurements. Do not treat an uncontrolled provider peak event as a causal lab result.
5. **Keep automatic source switching opt-in.** A single-quality feed cannot recover by buffering indefinitely when delivery is below real time. Offer an authorized alternate feed only when connection capacity and event identity permit it.

## First measurable experiment

After `DEV-08`, run `PLAY-08` on the same Shield, feed, provider account, and network:

1. Baseline with `Balanced`; candidate with `Steady` or `Low latency`, not both in one comparison.
2. Run ten cold starts and ten warm returns for each profile, then twenty guide-browse/channel-return cycles without changing the selected feed during browsing.
3. Record first visible frame, first ready, involuntary waiting, stall count and duration, buffer reserve, player identity, failovers, errors, and live delay only when a trustworthy source clock exists.
4. Keep picture quality, audio/caption selection, provider connection count, and channel identity as guardrails.
5. Promote a candidate only if it improves the chosen primary outcome without worsening startup, live delay, connection behavior, or player continuity. Otherwise restore `Balanced` and retain the trace for diagnosis.

The first implementation should use the existing Stream info surface and local redacted export. It should not add a cloud dependency, a proxy, a second player, or a new provider connection.

## Unsupported assumptions and risks

- Many IPTV feeds are fixed-quality MPEG-TS or single-variant HLS; adaptive bitrate switching may not exist.
- A 3-second outage, shaped bandwidth, decoder failure, or thermal trial needs a controlled fixture or network harness. It cannot be inferred safely from a live provider.
- Apple TV 4K and AVPlayer are not present in the Windows Shield build and require a later Apple checkpoint.
- Multiview and three-household-screen tests would consume additional decoders and provider connections; they are outside the one-player milestone.
- The proposal’s startup, rebuffer, dropped-frame, sync, and viewing-duration numbers are candidate measurements, not release gates until support tiers, percentiles, source constraints, and sample sizes are agreed.

## Rollback

Keep `Balanced` as the default. The existing persisted buffer-profile selector can restore the baseline without changing the player architecture. Disable timeline capture independently if its overhead or storage grows beyond the bounded limit. No diagnostic export should be uploaded automatically.
