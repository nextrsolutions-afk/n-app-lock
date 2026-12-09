# Android app discovery and usage access

The first app inventory implementation queries launchable activities using
ACTION_MAIN + CATEGORY_LAUNCHER. Results are subject to Android package
visibility and may not represent every installed package.

The foreground-app probe reads recent UsageEvents.Event.ACTIVITY_RESUMED
events through UsageStatsManager. It returns a best-effort signal only.
It is not, by itself, a complete app-lock engine and cannot guarantee that
every app launch will be intercepted.

Before enabling protection, the product must:
- explain Usage Access in plain language;
- send the user to Android's Usage Access settings screen;
- confirm the special access is actually granted;
- handle no-data, stale-data, screen-off, multi-window, and OEM battery cases;
- test on multiple Android versions and manufacturers;
- avoid silently escalating to Accessibility or overlay permissions.

QUERY_ALL_PACKAGES is intentionally not declared at this stage. It is a
restricted permission on Google Play and needs a legitimate, policy-compliant
core use case and review. The initial app picker is limited to launcher-visible
apps; expanding it requires a separate package-visibility policy decision.
