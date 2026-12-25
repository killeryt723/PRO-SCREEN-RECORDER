# Public repository audit, 26 December 2026

**Result: no credential, signing key or personal contact detail found in what was scanned.**

Scanned: all 207 non-directory git objects on every branch and tag (33 commits), logs of all 30
workflow runs, and the three released APKs. Method: pattern search for GitHub, Supabase, cloud and
API keys, private keys, database/SMTP URLs, password assignments, emails and phone numbers.
A pattern search cannot prove that no secret exists.

Not readable from the build session: repository Actions secrets and variables, deploy keys,
webhooks, Actions settings and the cache list.

## Open risks (not leaks)

1. **Test signing key in the Actions cache.** In a public repository, a workflow run for a pull
   request can read caches made on `main`. Someone whose run is allowed could copy the test key
   and sign an APK that updates the test app. No forks or pull requests existed at audit time.
   Owner setting: Settings > Actions > General > "Require approval for all external contributors",
   and do not approve runs from unknown people. The permanent release key must never be cached:
   keep it in Actions secrets.
2. **Test APKs are debug builds**, so a computer with USB debugging access to the phone can read
   the app's private files. The stable release must be a non-debuggable release build.
3. Screenshots and emulator recordings on the `ci-shots` branch are public.
