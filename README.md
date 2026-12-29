<div align="center">

<img src="fastlane/metadata/android/en-US/images/icon.png" width="128" alt="CavyLife icon">

# CavyLife

A guinea pig keeps you company while you fast, eat, train and build habits.

[![Release](https://img.shields.io/github/v/release/TACS1997/cavylife-app?include_prereleases&label=release)](https://github.com/TACS1997/cavylife-app/releases)
[![Tests](https://github.com/TACS1997/cavylife-app/actions/workflows/tests.yml/badge.svg)](https://github.com/TACS1997/cavylife-app/actions/workflows/tests.yml)
[![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-blue)](LICENSE)
[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-support-FFDD00?logo=buymeacoffee&logoColor=black)](https://buymeacoffee.com/tacs1997)

[Português](#português)

</div>

<p align="center">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="24%" alt="Screenshot 1">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="24%" alt="Screenshot 2">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="24%" alt="Screenshot 3">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="24%" alt="Screenshot 4">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="24%" alt="Screenshot 5">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="24%" alt="Screenshot 6">
</p>

A fasting, food, exercise and habits log for Android, kept company by a guinea pig. It's free, with no accounts or ads, and your data stays on your phone. English and Portuguese (Portugal).

> **CavyLife is a work in progress.** I'm still working on it, so some things may change or not work yet. If you have a suggestion, an idea or a problem to report, [open an issue on GitHub](https://github.com/TACS1997/cavylife-app/issues). English and Portuguese are both fine.

**[Download the latest version](https://github.com/TACS1997/cavylife-app/releases/latest)** · [Tutorial](TUTORIAL.md) · [Privacy](PRIVACY.md) · [Report a problem](https://github.com/TACS1997/cavylife-app/issues) · [Buy me a coffee](https://buymeacoffee.com/tacs1997)

> **CavyLife is not a medical device and gives no medical advice.** Its numbers are estimates. Talk to a doctor before fasting if you have diabetes, take blood-pressure or heart medication, are pregnant or breastfeeding, are under 18, are underweight or have had an eating disorder. Stop the fast if you feel unwell.

## What it does
- Fasting timer with goals, reminders and history
- Meals and foods, with a barcode scanner and a shopping list
- Water, weight, body measurements and sleep
- Workouts, alone or with a second phone nearby
- Medicine reminders, habits and reading
- Tasks and notes, with widgets for the home screen, and a page to use them on the PC
- Reads steps, sleep, heart rate, weight and workouts from Health Connect, if you allow it
- Optional backup to your own Google Drive

## Install
You need Android 11 or newer.

1. Download `CavyLife.apk` from the [latest version](https://github.com/TACS1997/cavylife-app/releases/latest) on your phone and open it.
2. If Android asks, allow your browser to install apps, then tap Install.

The app tells you when there's a new version. Some features need Google Play services: Google Drive backup, the barcode scanner, reading a scale screenshot and training on two phones.

Good to know: units are metric, and the packaged foods, shops and prices are mostly Portuguese.

**Check the APK (optional):** official versions are signed with the certificate below. `apksigner verify --print-certs file.apk` shows it, and so does [AppVerifier](https://github.com/soupslurpr/AppVerifier).

```
SHA-256 c381bb9ad8783445378f8068c3755f272c7a40c8463460c70454b775c01f46b6
```

[Obtainium](https://github.com/ImranR98/Obtainium) can also install and update the app from `https://github.com/TACS1997/cavylife-app`.

## Build
You need JDK 21 or newer and the Android SDK.

```
./gradlew testDebugUnitTest assembleDebug
```

Without a signing key, release builds are signed with the debug key. They won't install over the official version, and Google Drive backup won't work in them.

## Licence
The code is under the [GPL-3.0](LICENSE). Food data, photos and fonts keep their own licences (Open Food Facts under ODbL, Ciqual, USDA, Wikimedia Commons and others). The texts are in [`app/src/main/assets/licences`](app/src/main/assets/licences) and the credits are in the app.

---

# Português

Um registo de jejum, alimentação, exercício e hábitos para Android, na companhia de um porquinho-da-índia. É grátis, sem contas nem anúncios, e os teus dados ficam no telemóvel.

> **O CavyLife ainda está em desenvolvimento.** Continuo a trabalhar nele, por isso algumas coisas podem mudar ou ainda não funcionar. Sugestões, ideias e problemas são bem-vindos: [abre um tema no GitHub](https://github.com/TACS1997/cavylife-app/issues), em português ou em inglês.

**[Transferir a última versão](https://github.com/TACS1997/cavylife-app/releases/latest)** · [Tutorial](TUTORIAL.md#português) · [Privacidade](PRIVACY.md#português) · [Comunicar um problema](https://github.com/TACS1997/cavylife-app/issues) · [Pagar-me um café](https://buymeacoffee.com/tacs1997)

> **O CavyLife não é um dispositivo médico nem dá conselhos médicos.** Os números são estimativas. Fala com um médico antes de fazer jejum se tens diabetes, tomas medicação para a tensão ou o coração, estás grávida ou a amamentar, tens menos de 18 anos, estás abaixo do peso ou já tiveste um distúrbio alimentar. Para o jejum se te sentires mal.

**Instalar (Android 11 ou mais recente):** transfere `CavyLife.apk` da [última versão](https://github.com/TACS1997/cavylife-app/releases/latest) no telemóvel, abre-o e, se o Android pedir, deixa o navegador instalar apps. A app avisa quando houver uma versão nova.

A cópia no Google Drive, o leitor de códigos de barras, a leitura da imagem da balança e o treino com dois telemóveis precisam dos serviços Google Play.

O código tem a licença [GPL-3.0](LICENSE). Os dados de alimentos, as fotografias e os tipos de letra mantêm as licenças próprias.

---

## Buy me a coffee / Pagar-me um café

This app is free and has no ads. If you like it, you can buy me a coffee. It's optional and unlocks nothing in the app.

Esta app é grátis e não tem anúncios. Quem gostar dela pode pagar-me um café. É opcional e não desbloqueia nada na app.

<a href="https://buymeacoffee.com/tacs1997"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" height="50" alt="Buy me a coffee"></a>
