# ArrowFlow 3D website

A standalone Next.js project with static export. Android development and the previous docs site are independent.

## Develop

Use Node 22 or newer and npm. Run these commands in website.

    npm ci
    npm run dev

Open http://localhost:3000. No API keys, database or Android SDK are needed.

## Build and test

    npm run build
    npm test

Tests serve out/ temporarily on loopback. They require desktop Google Chrome and write screenshots to reports/. The test server closes on completion. Do not open the exported HTML via file URLs.

## Release configuration

Copy .env.example to .env.local and set SITE_URL to the final HTTPS origin without a path. Leave PLAY_STORE_URL empty until the dev.arrowflow listing is available, then set it to the verified Google Play details URL. Run the production build after every configuration change.

Without SITE_URL the preview uses localhost canonicals and noindex. With a public origin the exported homepage, privacy policy, structured data, Open Graph and Twitter cards, sitemap.xml and robots.txt use the release configuration. Verify the sharing graphic, support email, current game behaviour and host privacy terms before launch.

Deploy only out/ to the root of a static HTTPS host with directory indexes and 404.html support. No Node server is needed after export. This configuration does not target a GitHub Pages repository subpath.

## Content

The 16-arrow puzzle uses the project’s original demo geometry. The screenshots are WebP versions of the Android captures under milestones. The two self-hosted fonts have license files in public. Edit app/site.js for FAQ, contact details and metadata. The website does not send player actions to an external service.