# IRVISUV — Infrared & UV/Vis Spectral Atlas Android App

Native Kotlin + Jetpack Compose Android application for fast, offline access to quantitative ultraviolet, visible, and infrared (**UV/Vis & IR**) absorption cross-sections of gaseous molecules of atmospheric and environmental interest.

---

## 🌟 Key Features

- **100% Offline Access**: Pre-loaded SQLite/Room database populated on first launch—no network or storage permissions required.
- **Dual Spectral Range (UV/Vis & IR)**: More than 135 offline datasets covering UV/Vis photolysis spectra and Infrared (IR / NIR / MIR) vibrational-rotational absorption cross-sections from the MPI-Mainz and NIST reference collections.
- **Interactive X-Axis Unit Toggle**: Instantly switch plot units between **Wavelength ($\text{nm}$)**, **Wavelength ($\mu\text{m}$)**, and **Wavenumber ($\text{cm}^{-1}$)**.
- **Infrared Rotational-Vibrational Band Auto-Annotation**: Automatically detects molecular formulas and draws dashed reference lines with scientific labels for prominent vibrational modes (e.g. $\text{CO}_2$ asymmetric stretch at $4.26\ \mu\text{m}$ / $2,349\text{ cm}^{-1}$).
- **Automatic Subscript Formatting**: Chemical formulas automatically render with proper chemical subscripts (e.g. $\text{C}_3\text{H}_6\text{O}$, $\text{O}_3$, $\text{NO}_2$, $\text{C}_6\text{H}_6$, $\text{HNO}_3$).
- **Isomer Differentiation**: Distinguishes structural isomers sharing identical chemical formulas (e.g., Methyl Vinyl Ketone vs Methacrolein vs Crotonaldehyde).
- **Bilingual & Case-Insensitive Search**: Search by formula (raw or subscript), species name, CAS registry number, author, or source file.
- **Spectral Domain & Family Filter Chips**: One-tap filtering for UV/Vis, Infrared, chemical families, and spectral bands ($\text{UV-C}$, $\text{UV-B}$, $\text{UV-A}$, $\text{Visible}$).
- **Interactive Spectrum Canvas Plot**:
  - Linear / Logarithmic Y-axis scale toggle.
  - Touch/drag interactive crosshairs with real-time target point inspection ($\lambda$, $\sigma$, $\tilde{\nu}$).
- **Tropospheric Photolysis Rate ($J$-Value) Estimator**: On-device integration of solar actinic flux $F(\lambda)$ to estimate photolysis rate $J$ ($\text{s}^{-1}$) and atmospheric photolysis lifetime ($\tau$).
- **Dynamic Theme Mode (Auto, Light, Dark)**: Seamless switching between Auto, Light, and Dark themes with a one-tap top app bar toggle.
- **Data Table & One-Click Copy**: View raw data points in a searchable table and copy formatted data directly to clipboard.
- **Custom File Import & Scientific Sharing**: Import ASCII/CSV and JCAMP-DX spectrum files; export data as CSV or JCAMP-DX.

---

## 🛠️ Build & Requirements

1. **Android Studio**: Android Studio Ladybug or newer.
2. **Target SDK**: Android 16 (API 36), Minimum SDK: Android 8.0 (API 26).
3. **JDK**: Java 17.
4. **Gradle Build**:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest connectedDebugAndroidTest
   ```

---

## 📖 Offline Dataset & Provenance

The app ships pre-packaged reference datasets sourced from the frozen snapshot of the **MPI-Mainz UV/VIS Spectral Atlas** (Zenodo DOI `10.5281/zenodo.6951`) and quantitative gas-phase **NIST Coblentz Infrared Spectra**.

Additional UV/Vis spectra are sourced from the NIST Chemistry WebBook JCAMP-DX compilations. The app converts logarithmic molar extinction coefficients to molecular cross sections before database import.

### Citation
> Keller-Rudek, H., Moortgat, G. K., Sander, R., and Sörensen, R. (2013), *The MPI-Mainz UV/VIS Spectral Atlas of Gaseous Molecules of Atmospheric Interest*, Earth System Science Data 5, 365–373. DOI: [10.5194/essd-5-365-2013](https://doi.org/10.5194/essd-5-365-2013).

---

## 📬 Contact & Support

For questions, feedback, or dataset contributions, please contact:
- **Email**: [physicsnik@gmail.com](mailto:physicsnik@gmail.com)
- **Repository**: [https://github.com/physicsnik/UVVIS](https://github.com/physicsnik/UVVIS)
