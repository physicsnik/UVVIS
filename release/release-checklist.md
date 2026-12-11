# Google Play Release Checklist

Before upload:

- Review the privacy policy at https://physicsnik.github.io/UVVIS/privacy-policy.html.
- Review the Terms of Service at https://physicsnik.github.io/UVVIS/terms-of-service.html.
- Enable GitHub Pages with the GitHub Actions source in repository Settings > Pages.
- Complete the Google Play Data safety declaration using `data-safety.txt`.
- Complete App access and content rating declarations.
- Upload `IRVISUV-1.1.1-aab-3.aab` to the internal testing track.
- Confirm package name `com.xx.uvvis`.
- Confirm version code `3` and version name `1.1.1`.
- Confirm target SDK 36.
- Upload the 512 x 512 app icon and a 1024 x 500 feature graphic.
- Upload at least two phone screenshots.
- Add the store listing text from `store-listing.txt`.
- Keep the upload keystore and passwords outside source control.
- If Play App Signing is enabled, download and preserve the Play app-signing certificate.
- Test the internal track update from the previous version.

Signing:

- Upload keystore: `uvvis-release.jks`
- Alias: `uvvis-release`
- Signing details are stored only in local properties.

Build verification:

- Unit tests pass.
- Debug build passes.
- Release build and App Bundle pass.
- R8/resource shrinking has been verified.
