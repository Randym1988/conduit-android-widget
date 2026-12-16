# Development status

Phase 0 records a source investigation at Android `def05c8f9342` and iOS
`4e3f7c1b23cd4ecb6dea93b08c6de7136ad5bde3`. The implementation, device
acceptance tests and performance measurements are future work.

| Area | Status |
| --- | --- |
| Android baseline | Verified existing RemoteViews provider, launcher resources, launch handlers and code paths for account, voice, roster, Pulse and notifications. |
| iOS comparison | Verified WidgetKit configuration and snapshot code by source inspection. Runtime behavior and launcher rendering were outside Phase 0. |
| Rendering recommendation | Extend RemoteViews and retain the existing provider identity. Revisit Glance if layout complexity warrants a measured comparison. |
| Data access | Start with generic actions and bounded projections of already loaded data. No additional backend service is required. |

## Open decisions

- Confirm the stable identifier and source of authorization for dashboard,
  profile and agent binding. Check the same-dashboard fast path in
  `Connection.switchProfile` independently of dashboard-change callbacks.
- Decide whether preview opt-in is acceptable given launcher retention.
  Agree on expiry windows by data type and behavior when the host delays
  redraw. Validate restore and reconfiguration support across launchers.
- Confirm which capability-gated Pulse and agent data is available from
  existing app updates. Define expected freshness when users rarely open
  the corresponding screen, especially with push disabled.
- Get maintainer feedback on parity, naming and per-instance appearance.
  Agree on performance budgets after measuring the existing launcher widget.

See [architecture](ARCHITECTURE.md), [compatibility](COMPATIBILITY.md),
[roadmap](ROADMAP.md) and [test plan](TEST_PLAN.md).
