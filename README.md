# UV/Vis Atlas Android App

Native Kotlin + Jetpack Compose Android application for fast, offline access to the **MPI-Mainz UV/VIS Spectral Atlas of Gaseous Molecules of Atmospheric Interest**.

---

## 🌟 Key Features

- **100% Offline Access**: Pre-loaded SQLite/Room database populated on first launch—no network or storage permissions required.
- **Rich Chemical Species Coverage**: Comprehensive offline datasets for atmospheric gases, radicals, VOCs, halocarbons (CFCs), terpenes, and carbonyl structural isomers ($\text{O₃}$, $\text{NO₂}$, $\text{SO₂}$, $\text{HNO₃}$, $\text{HCHO}$, $\text{C₃H₆O}$, $\text{C₄H₆O₂}$, $\text{C₆H₆}$, $\text{C₇H₈}$, $\text{PAN}$, etc.).
- **Automatic Subscript Formatting**: Chemical formulas automatically render with proper chemical subscripts (e.g. $\text{C₃H₆O}$, $\text{O₃}$, $\text{NO₂}$, $\text{C₆H₆}$, $\text{HNO₃}$).
- **Isomer Differentiation**: Distinguishes structural isomers sharing identical chemical formulas (e.g., Methyl Vinyl Ketone vs Methacrolein vs Crotonaldehyde for $\text{C₄H₆O}$; Acetone vs Propanal for $\text{C₃H₆O}$; m-Xylene vs o-Xylene vs p-Xylene vs Ethylbenzene for $\text{C₈H₁₀}$).
- **Bilingual & Case-Insensitive Search**: Search by formula (raw or subscript), species name, CAS registry number, author, or source file.
- **Spectral Band Quick Filter Chips**: One-tap filtering for $\text{UV-C}$ (100–280 nm), $\text{UV-B}$ (280–315 nm), $\text{UV-A}$ (315–400 nm), and $\text{Visible}$ (400–700 nm) bands.
- **Interactive Spectrum Canvas Plot**:
  - Linear / Logarithmic Y-axis scale toggle.
  - Touch/drag interactive crosshairs with real-time target point inspection ($\lambda$, $\sigma$).
  - Density-independent scaling for crisp axis labels on all screen densities.
- **Tropospheric Photolysis Rate ($J$-Value) Estimator**: On-device integration of solar actinic flux $F(\lambda)$ to estimate photolysis rate $J$ ($\text{s}^{-1}$) and atmospheric photolysis lifetime ($\tau$).
- **Peak Identification & Statistics**: Automatically highlights peak wavelength ($\lambda_{max}$) and maximum absorption cross section ($\sigma_{max}$).
- **Data Table & One-Click Copy**: View raw data points in a searchable table and copy formatted data directly to the clipboard for Excel, Python/Matplotlib, or Origin.
- **Custom File Import & CSV Sharing**: Import custom ASCII/CSV spectrum text files via Android file picker or export data as CSV.
- **Custom App Icon**: Adaptive app icon featuring a 32-level rainbow Gaussian wave packet on a transparent background.

---

## 🛠️ Build & Requirements

1. **Android Studio**: Android Studio Ladybug or newer.
2. **Target SDK**: Android 15 (API 35), Minimum SDK: Android 8.0 (API 26).
3. **JDK**: Java 17.
4. **Gradle Build**:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```

---

## 📖 Offline Dataset & Provenance

The app ships pre-packaged reference datasets sourced from the frozen snapshot of the **MPI-Mainz UV/VIS Spectral Atlas** (Zenodo DOI `10.5281/zenodo.6951`). Users can also import additional ASCII/CSV spectrum text files (`.txt`) directly from phone storage.

### Citation
> Keller-Rudek, H., Moortgat, G. K., Sander, R., and Sörensen, R. (2013), *The MPI-Mainz UV/VIS Spectral Atlas of Gaseous Molecules of Atmospheric Interest*, Earth System Science Data 5, 365–373. DOI: [10.5194/essd-5-365-2013](https://doi.org/10.5194/essd-5-365-2013).

---

## 📬 Contact & Support

For questions, feedback, or dataset contributions, please contact:
- **Email**: [physicsnik@gmail.com](mailto:physicsnik@gmail.com)
- **Repository**: [https://github.com/physicsnik/UVVIS](https://github.com/physicsnik/UVVIS)
