# Hollow HTML Viewer

Independent Android HTML Viewer replacement based on the former Hollow Convert repository.

- JavaScript-enabled Android WebView
- Open standalone HTML files or choose a project folder
- Relative local HTML, CSS, JS, ES module, image, font, JSON and WASM asset loading in folder mode through WebViewAssetLoader
- No HTTP server and no INTERNET permission
- Mobile zoom and back navigation

## Build
GitHub Actions builds a debug APK on pushes to `hollow-html-viewer` or `main`. Download the `Hollow-HTML-Viewer-debug-apk` artifact from a successful run.

## Android identity
Application ID: `com.hollowshote.htmlviewer`. This installs as a separate app. Android cannot update the preinstalled Android HTML Viewer in place without its original package identity and signing key; this project does not impersonate or overwrite the system app.

## Current limitations
Early implementation; not yet compiled or device-tested. Folder mode supports relative asset requests. Projects requiring a real server, external network access, service workers or server-side APIs may need adjustments. Standalone file mode may not have access to sibling assets; use folder mode for multi-file projects.