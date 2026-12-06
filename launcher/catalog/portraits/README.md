# India Continue Watching portrait feed

The launcher downloads a single regional archive from [the India portrait endpoint](https://sweep-tv-catalog.akhiltaneja04.workers.dev/catalog/portraits/IN.zip). The same archive is available to every device in India. The request contains no title, app history, playback position, or personal TMDB key. The publisher builds it from the accepted India library plus independently verified provider listings in `supplements.json`. Adding a listing there uses the same matching and image checks as any other record.

## Version 1

[Machine-readable JSON Schema](schema.json)

The ZIP contains UTF-8 `index.json` and JPEG files named `<sha256>.jpg`. The index has integer `version`, two-letter string `region`, and an array `titles`. Each row contains the provider slug, catalogue work ID, media kind (`movie` or `tv`), display title, year, and a list of verified provider title IDs. Year is a string and may be empty. A verified finished series may include integer `finalSeason`, the highest confirmed regular season. Rows without verified portraits remain in the index to detect ambiguous title matches. Only rows with artwork have `sha256` (lowercase hex), `width`, and `height` (integer pixels). The digest covers the exact bundled JPEG bytes.

### Sample payload

```json
{
  "version": 1,
  "region": "IN",
  "titles": [
    {
      "provider": "prime",
      "id": "tt31925820",
      "kind": "tv",
      "title": "Dupahiya",
      "year": "2025",
      "providerIds": [
        "0TMZ739WDSSD02I8AFC7XQ105B"
      ],
      "sha256": "53148d5495c6bc31e1f56d347ac42f92be5fb859dc46a034562bbc13cf5e7b14",
      "width": 200,
      "height": 300
    }
  ]
}
```

## Launcher integration

1. The Sweep engine refreshes this fixed regional URL in the background. The APK includes a seed archive for offline first use. A valid download replaces the current archive atomically. The client keeps the last complete archive after a failed refresh and revalidates successful downloads after six hours.
2. Continue Watching reads the installed app package, provider link, Android content ID, title and content type locally. An exact provider title ID has priority. Otherwise the provider, normalized title and media kind must identify one catalogue row. A known release year can disambiguate two works. For an episode, the season can rule out a finished series whose verified final season is lower. An unknown season count never removes a candidate. These are title-level posters. If identifying a particular season would require guessing between works, the card keeps its title and progress.
3. The publisher decodes and measures source images, rejects landscape and square images, and produces JPEGs up to 200 × 300. The TV verifies the extracted JPEG digest and its actual dimensions before assigning a portrait. It stores that image in the app’s regional portrait cache before writing the Continue Watching snapshot. The snapshot saves a relative file path and playback progress. Existing landscape artwork can still appear when the card is selected.
4. The publisher keeps private catalogue state on the runner. The public ZIP contains only the allowlisted index fields and JPEGs. An index entry describes a work on the provider and does not imply that a subscription includes access.

## Regression identities

| Work | Verified provider title ID | IMDb work |
| --- | --- | --- |
| Dupahiya | [prime 0TMZ739WDSSD02I8AFC7XQ105B](https://www.primevideo.com/detail/0TMZ739WDSSD02I8AFC7XQ105B) | tt31925820 |
| Adarsh Baal Vidyalaya | [prime 0IR9VI8C4BBY3HMFMTDKFZ5RP5](https://www.primevideo.com/detail/0IR9VI8C4BBY3HMFMTDKFZ5RP5) | tt40856520 |
| Gram Chikitsalay | [prime 0O0Y3RM5NIGN9SMVL6098UHNBR](https://www.primevideo.com/detail/0O0Y3RM5NIGN9SMVL6098UHNBR) | tt34773311 |
| Spider-Noir | [prime 0TPA7F48GEJVGD8KKM1NC6QQ9Q](https://www.primevideo.com/detail/0TPA7F48GEJVGD8KKM1NC6QQ9Q) | tt30460310 |
| The Super Mario Galaxy Movie | [jiohotstar 1271669415](https://www.hotstar.com/in/movies/the-super-mario-galaxy-movie/1271669415) | tt28650488 |
| The Super Mario Galaxy Movie | [prime 0PBFG5N3HA86BJ9IED4VCLMBIO](https://www.primevideo.com/detail/0PBFG5N3HA86BJ9IED4VCLMBIO) | tt28650488 |


### Banner support in .173

A row can include an optional `banner` object with its own `sha256`, `width`, and `height`. Its JPEG uses the same content-addressed filename as a portrait, with a landscape aspect ratio of at least 1.2 and a maximum resolution of 384 × 216. The publisher prefers an independently corroborated StreamRadar candidate for each orientation, then the matched TMDB artwork. Previously verified portrait supplements stay supported. A row can carry either role or both. Older launchers ignore the banner field.

The launcher first checks app-published artwork and the same app’s title-level Android TV channels. It can display a verified banner-only match in a wide reel slot. The snapshot records the banner separately from the playback image. The India download and all local matching work without a personal TMDB key.
