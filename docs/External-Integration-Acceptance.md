# External integration acceptance

This checklist is evidence-driven and does not authorize a provider, paid plan, or credential storage. Sample fixtures remain the default until the corresponding approval is recorded.

## FAN-04 · Fantasy play events

- [ ] Approved read-only event source and permitted scope recorded.
- [ ] Player-linked event IDs and provider point values are present.
- [ ] Duplicate event updates do not double-count points.
- [ ] Shield recap refresh leaves the existing Media3 player untouched.

## API-03 · OpenSubtitles

- [ ] Authorized key and permitted test title are available at runtime only.
- [ ] Search, download, language filtering, and cue attachment pass on Shield.
- [ ] Key, download URL, caption bytes, and provider URL are absent from logs and backups.
- [ ] VOD playback remains uninterrupted during subtitle attachment.

## API-04 · Caption translation

- [ ] On-device Whisper-compatible benchmark records acceptable latency and quality.
- [ ] Dutch-to-English and Spanish-to-English live tests pass with explicit consent.
- [ ] Optional Gemini/OpenAI use has a budget cap and user consent.
- [ ] Translation failure leaves the original captions and stream available.

## API-05 · Yahoo Fantasy

- [ ] Yahoo access approval and read-only OAuth scope are recorded.
- [ ] Player-linked events map into the normalized adapter without inferred plays.
- [ ] OAuth tokens remain outside source control, backups, logs, and playback URLs.
- [ ] Sample scores remain the offline fallback.

## API-06 · SportsDataIO

- [ ] License, cost, rate, and permitted-use approval are recorded.
- [ ] Authorized live data is tested; trial or scrambled feeds are not acceptance evidence.
- [ ] Provider failures degrade to labeled fixtures without affecting playback.

## Sign-off record

Record provider, test date, device, app build, and pass/fail result here. Do not paste credentials, tokens, private URLs, or raw stream addresses.

- Provider/test: _pending_
- Device/build: _pending_
- Result: _pending_

### Fixture coverage for shared football plays

The normalized parser validates a record before giving it a place in the recap. A quarterback and receiver can both earn points on the same event. Within a snapshot, later valid records for the same event and player replace earlier records, with final status taking precedence over active status. Provider delivery order must be confirmed before enabling live events. Score corrections between snapshots must be tested against an authorized source. Standard and PPR scoring accept finite negative yardage.

### Local translation evaluation · December 18, 2026

One cold run per language and model using whisper.cpp v1.7.6, two CPU threads, GPU disabled, Linux workspace. eSpeak NG at 145 words per minute generated short Spanish (6.376 s) and Dutch (6.037 s) football clips about the kickoff time and New York possessing the ball. The same English reference was used for all runs. Word error rate includes insertions and may exceed 100%. Synonyms and number formatting affect the metric.

| Multilingual weights | Spanish elapsed | Spanish word error | Dutch elapsed | Dutch word error |
|---|---:|---:|---:|---:|
| tiny | 3.48 s | 106.7% | 9.08 s | 113.3% |
| base | 4.36 s | 60.0% | 4.10 s | 46.7% |
| small | 10.73 s | 46.7% | 12.50 s | 33.3% |

No model passed semantic review in both languages. Base changed the Dutch game report to a weather report. Small lost the Spanish kickoff time and mistranslated possession in Dutch. Keep automatic translation off. Actual Shield latency, live speech, crowd noise and caption synchronization remain untested. Repeat using approved human speech before making a deployment decision.
