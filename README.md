# IRVISUV — Infrared & UV/Vis Spectral Atlas Android App

Native Kotlin + Jetpack Compose Android application for fast, offline access to quantitative ultraviolet, visible, and infrared (**UV/Vis & IR**) absorption cross-sections of gaseous molecules of atmospheric and environmental interest.

---

## 🌟 Key Features

- **100% Offline Access**: Pre-loaded SQLite/Room database populated on first launch—no network or storage permissions required.
- **Dual Spectral Range (UV/Vis & IR)**: 143 offline datasets covering UV/Vis photolysis spectra and Infrared (IR / NIR / MIR) vibrational-rotational absorption cross-sections from the MPI-Mainz and NIST reference collections.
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
- **Advanced Spectroscopic Analysis (New in v1.2.0)**:
  - **Automated Peak Detection & FWHM**: Identifies absorption peak wavelengths ($\lambda_{\text{max}}$), maximum cross-sections, and Full Width at Half Maximum (FWHM).
  - **Derivative Spectroscopy**: Compute $1^{\text{st}}$ and $2^{\text{nd}}$ derivatives ($d\sigma/d\lambda$, $d^2\sigma/d\lambda^2$) with smoothing to resolve fine vibrational structures.
  - **Spectral Band Area Integration**: Integrate cross-sections over custom wavelength bands ($\int \sigma(\lambda) d\lambda$).
  - **Temperature-Dependent Interpolation**: Interpolate cross-sections between different temperature records ($T_{\text{low}}$ to $T_{\text{high}}$).
  - **Visible Spectrum Color Gradient & Zoom Presets**: Visual color strip ($380–780\text{ nm}$) along the plot axis and quick-zoom buttons for $\text{UV-C}$, $\text{UV-B}$, $\text{UV-A}$, and $\text{Visible}$ bands.

- **Spectrum Provenance & Quality**: Copyable record citations, original-source links, reported uncertainty coverage, uncertainty bars on manageable plots, and related measurements.
- **Comparison & Batch Analysis**: Normalize overlays per peak, align to the shared wavelength interval, inspect all curves with a shared cursor, integrate custom wavelength bands, and share batch peak/band reports.
- **Photolysis Workbench**: Estimate J with trapezoidal integration, a locally saved user-supplied quantum yield, selectable reference-flux scaling, lifetime, and wavelength contribution breakdown.
- **Reaction Links**: Browse qualitative photolysis channels and jump to available offline product spectra; branching ratios and yields are not implied.
- **Saved Collections**: Save, reload, delete, and share named selections of offline spectra.
- **Plot Export**: Share source-attributed PNG and SVG plots with wavelength units, plus CSV/JCAMP data exports.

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

The app ships pre-packaged reference datasets sourced from the **MPI-Mainz UV/VIS Spectral Atlas** and quantitative gas-phase **NIST Coblentz Infrared Spectra**. The offline collection includes recommended and measured chlorine, bromine, and iodine spectra:

- `Cl2_HubingerNee(1995)_295K_190-500nm.txt` and `Cl2_JPL-2010(2011)_298K_260-550nm(rec).txt`
- `Br2_IUPAC(2007)_298K_200-500nm(rec).txt`
- `I2_JPL-2010(2011)_295K_185-700nm(rec).txt`

These numeric wavelength (nm) / absorption cross-section (cm² molecule⁻¹) points are distributed by the Atlas; the recorded names preserve source, temperature, and range metadata. See the [MPI-Mainz Atlas](https://www.uv-vis-spectral-atlas-mainz.org/uvvis/) and its [frozen Zenodo snapshot](https://zenodo.org/records/6951) (CC BY 4.0). Individual source records: [Cl₂ Hubinger & Nee (1995)](https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Halogens%2Bmixed%20halogens/Cl2_HubingerNee%281995%29_295K_190-500nm.txt), [Cl₂ JPL recommendation](https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Halogens%2Bmixed%20halogens/Cl2_JPL-2010%282011%29_298K_260-550nm%28rec%29.txt), [Br₂ IUPAC recommendation](https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Halogens%2Bmixed%20halogens/Br2_IUPAC%282007%29_298K_200-500nm%28rec%29.txt), and [I₂ JPL recommendation](https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Halogens%2Bmixed%20halogens/I2_JPL-2010%282011%29_295K_185-700nm%28rec%29.txt).

Additional UV/Vis spectra are sourced from the NIST Chemistry WebBook JCAMP-DX compilations. The app converts logarithmic molar extinction coefficients to molecular cross sections before database import.

### Citation
> Keller-Rudek, H., Moortgat, G. K., Sander, R., and Sörensen, R. (2013), *The MPI-Mainz UV/VIS Spectral Atlas of Gaseous Molecules of Atmospheric Interest*, Earth System Science Data 5, 365–373. DOI: [10.5194/essd-5-365-2013](https://doi.org/10.5194/essd-5-365-2013).

---

## 📬 Contact & Support

For questions, feedback, or dataset contributions, please contact:
- **Email**: [physicsnik@gmail.com](mailto:physicsnik@gmail.com)
- **Repository**: [https://github.com/physicsnik/UVVIS](https://github.com/physicsnik/UVVIS)
