# Fantasy provider gates

SundayRoom keeps live fantasy integrations behind explicit approval and uses
labeled sample fixtures as the default path. The existing normalized play-event
adapter accepts only provider-supplied player-linked events; matchup totals do
not fabricate plays or scoring attribution.

## Yahoo Fantasy (`API-05`)

The local slice is ready for a read-only adapter: OAuth must be supplied by an
approved app, authorization must be runtime-only, and the returned events must
be mapped through the normalized event parser. `HttpFantasyPlayEventTransport`
provides the bounded HTTPS/runtime-token boundary for an approved normalized
event endpoint, while the Shield default remains the labeled sample matchup and
recap so playback does not depend on Yahoo access.

Acceptance still requires an approved OAuth app, a read-only account test, a
player-linked event fixture, and verification that OAuth values and provider
addresses never enter local state, diagnostics, backups, or logs. Yahoo OAuth is
not part of the default Shield path.

## SportsDataIO (`API-06`)

SportsDataIO is an evaluation-only provider boundary until license and cost
approval is recorded. Any future adapter can use the same runtime-only
transport with its API-key header, normalize only explicit player-linked events,
and fall back to the labeled sample recap when the provider is unavailable.

Acceptance requires license/cost approval and one authorized, non-scrambled
feed test. Trial, demo, or scrambled data cannot be used as evidence for live
playback or fantasy scoring. No provider credential, address, or stream data is
stored by the local model.

## Current checkpoint

The repository delivers the provider-neutral normalizer, attribution boundary,
sample fallback, and this credential-free readiness contract. `API-05` and
`API-06` remain open acceptance gates until their external approvals and
authorized tests pass.
