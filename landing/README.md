# Wabe landing page

[Public site](https://wabe.pixelgig.top/) · [Download](https://wabe.pixelgig.top/download) · [Release metadata](https://wabe.pixelgig.top/release.json)

Publish a GitHub release or prerelease with a universal APK attached. The newest published release with a supported APK wins. For builds hosted on GitHub without an attachment, include a raw.githubusercontent.com link to an APK in pixelgig/Wabe pinned to a 40-character commit. Publish only builds trusted for distribution.

The landing workflow sends a POST to /github-release. The Worker checks GitHub's signed OIDC token, audience, repository ID, workflow path and event. It obtains the release data from the public GitHub API and updates Workers KV. The page also rechecks stale data on a visit after five minutes. Allow time for KV propagation. Edited GitHub releases trigger a refresh too.

To retry, run **Refresh Wabe download** from the Actions tab. No webhook secret is required. A new Android release does not require deploying the page. For page changes run `node --test test.mjs` and `npx wrangler deploy` from this directory with the appropriate Cloudflare account.
