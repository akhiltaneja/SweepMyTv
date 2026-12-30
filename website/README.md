# SweepMyTV website

The live site at https://sweepmytv.com is served from the static files in `website/dist`. Run `npm run check` and `npm run dev` from this directory. The local server uses loopback port 4177 by default.

## Prepare a published preview

Download the newest signed release assets from [GitHub](https://github.com/akhiltaneja/SweepMyTv/releases) into an isolated directory outside the web root. Run `npm run prepare:site -- /path/to/release --apksigner /path/to/apksigner` from a checkout matching that release. The script checks the hashes, source version, release gates and signing certificate before staging the APK, manifest, notices and guide links. Keep APK binaries outside Git.

## Review and publish

Use Full for all launcher captures. Only include public-facing screens with no personal identifiers or credentials. Update the engine guide, sample date, version history and tested TVs separately when their evidence changes. A local TV check does not certify a separately built release binary.

Check the mobile and desktop layouts, guide links, copy button, filter reset, tested-TV search and download hash. The public domain uses Cloudflare Pages project **sweepmytv**. A deployment to the Vercel mirror alone does not update sweepmytv.com. Stage only public static files in a clean directory. Include the verified APK, preserve existing download URLs and exclude hosting configuration and dotfiles. Confirm the Pages production branch and check the public manifest and APK hash after publishing. Keep deployment credentials and TV backups outside published files.

## TV reports

The Tested TVs page at `/tvs/` reads `dist/tested-tvs.json`. Testers submit through the GitHub issue form in `.github/ISSUE_TEMPLATE/tv-test.yml`, which GitHub loads from the repository’s default branch. A maintainer adds reviewed reports to the JSON file. Keep entries tied to the model, OS, firmware when known, SweepMyTV version, and test date. Use `community` for reviewed owner reports, `verified` for our own on-device checks, and `issue` for a documented device problem. Set `reportUrl` to the originating public GitHub issue when available and record the checks still open in `limitations`. Keep optional cleanup observations and upstream references in the cleanup fields. Publish only device and test details the contributor intended to share.

## Guides and engine history

Maintain the first-launch and settings articles alongside the Home selector. Settings images with numbered callouts need a matching caption. Changes to Home handover and screensaver selection must preserve the device-specific recovery instructions.

The service version in `dist/recommendation-engine.json` is independent of launcher builds. Keep the latest engine entry first and the static badges in sync. Label the saved `examples.json` sample with its snapshot date. It demonstrates filters only.
