# SweepMyTV website

The live site at https://sweepmytv.com is served from the static files in `website/dist`. Run `npm run check` and `npm run dev` from this directory. The local server uses loopback port 4177 by default.

## Prepare a published preview

Download the newest signed release assets from [GitHub](https://github.com/akhiltaneja/SweepMyTv/releases) into an isolated directory outside the web root. Run `npm run prepare:site -- /path/to/release --apksigner /path/to/apksigner` from a checkout matching that release. The script checks the hashes, source version, release gates and signing certificate before staging the APK, manifest, notices and guide links. Keep APK binaries outside Git.

## Review and publish

Use Full for all launcher captures. Only include public-facing screens with no personal identifiers or credentials. Update the engine guide, sample date, version history and tested TVs separately when their evidence changes. A local TV check does not certify a separately built release binary.

Check the mobile and desktop layouts, guide links, copy button, filter reset, tested-TV search and download hash. Stage only the public web root on the linked Vercel project. Verify the staged release before promotion and recheck the public domain afterwards. Keep deployment credentials and TV backups outside published files.
