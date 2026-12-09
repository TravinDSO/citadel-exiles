# Citadel Exiles website

A one-page static site for the mod: `index.html`. The CSS is inside the page and there is no JavaScript.
This folder is not part of the mod. The release zip only packs `mod/`.

## How images work

Every image loads from this GitHub repo through `raw.githubusercontent.com`, not from the site host:

- Ship sprites come straight from `mod/graphics/ships/` on `main`. They update when the sprites change.
- Screenshots go in `site/screenshots/` (see below).

So the site host only needs to serve `index.html`.

## Add screenshots

1. Put the images in `site/screenshots/` as `shot-01.png` to `shot-06.png` (PNG or JPG, 1920x1080 is good,
   keep each under about 1 MB).
2. Commit and push them to `main`.
3. In `index.html`, find the `SCREENSHOTS` comment. In each slot, replace the
   `<div class="shot-empty">...</div>` line with:

   ```html
   <img src="https://raw.githubusercontent.com/TravinDSO/citadel-exiles/main/site/screenshots/shot-01.png" alt="The Citadel holds the line" loading="lazy">
   ```

4. Change the `<figcaption>` text to match the picture.

Slot 1 is the big one. More or fewer than six is fine: copy or delete whole `<figure>` blocks.

## Add the YouTube trailer

In `index.html`, find `YOUR_VIDEO_ID` and put the real video ID there. The ID is the part after `watch?v=`.
For `https://www.youtube.com/watch?v=abc123XYZ` the line becomes:

```html
src="https://www.youtube-nocookie.com/embed/abc123XYZ"
```

## Hosting

Pick one:

- **Any static host** (your own server, Netlify, Cloudflare Pages, etc.): upload only `index.html`.
  Images still come from GitHub.
- **GitHub Pages** (free, no other host needed): Pages can only publish the repo root or a folder named
  `docs/`. So rename `site/` to `docs/`, then go to repo **Settings > Pages**, pick **Deploy from a branch**,
  branch `main`, folder `/docs`. The page is then at `https://travindso.github.io/citadel-exiles/`.
  (If you rename the folder, change `site/screenshots/` to `docs/screenshots/` in the image links.)

## Preview locally

Open `index.html` in a browser. Or run a small server from the repo root:

```powershell
python -m http.server 8765 --directory site
```

Then open http://localhost:8765/. Images need an internet connection.

## When you release a new version

Update the version in the hero tag, the install table and the "What's new" list. The download buttons point
at `releases/latest`, so they never need changing.
