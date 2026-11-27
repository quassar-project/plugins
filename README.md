# Quassar Plugins

Two independent modules provide lexical highlighting and fixed SVG file icons. There are no tool windows, commands, context menus, background services, Maven model discovery, downloads or logo caches.

- Every `.tara` file uses the generic Tara icon inspired by a triangular Canarian pintadera, black on light themes and white on dark themes.
- Every `.itr` file uses the clean Itrules crown SVG. Template output stays plain regardless of its target language.

Tara uses the same token categories in both editors, checked against a shared corpus using VS Code’s actual TextMate grammar. IntelliJ’s Default and Darcula schemes use the VS Code Light+ and Dark+ Tara colors; other schemes inherit their standard syntax colors. Itrules keeps its original highlighting.

Both modules are registered in the root Maven reactor. Open this directory or reload its root POM in IntelliJ. The JetBrains POM declares the platform's compile-only SDK artifacts so its source code resolves through Maven; Gradle packages the plugin. Neither editor plugin depends on Maven at runtime.

| Module | Build tools | Artifact |
| --- | --- | --- |
| `vscode` | Node.js 22+ and npm | `vscode/quassar-java-sdk-0.1.0.vsix` |
| `jetbrains` | JDK 25 and included Gradle wrapper | `jetbrains/build/distributions/quassar-java-sdk-jetbrains-0.1.0.zip` |

The JetBrains baseline is platform 2026.3 (build 263), compiled against IntelliJ IDEA. Use JDK 25 or its bundled JBR. Gradle downloads IntelliJ unless `-PplatformPath=/path/to/IntelliJ` is supplied.

## Build and install

Ordinary Maven builds discover these modules without running npm or Gradle. Build their installable artifacts explicitly:

```sh
mvn -Pide-plugins package
mvn -Pide-plugins -pl vscode package
mvn -Pide-plugins -pl jetbrains package
```

`install` also installs the attached VSIX/ZIP to the local Maven repository. Nothing publishes to a marketplace. Maven can check JetBrains sources separately with JDK 25+:

```sh
mvn -f jetbrains/pom.xml compiler:compile compiler:testCompile
```

Native builds:

```sh
cd vscode
npm ci --ignore-scripts
npm test
npm run package

cd ../jetbrains
./gradlew test buildPlugin
./gradlew runIde
```

Install the VSIX through VS Code's **Install from VSIX**, or the ZIP through IntelliJ's **Install Plugin from Disk**. Disable the original Itrules plugin because both own `.itr` files. In VS Code, language icons remain subject to the active file icon theme; the extension does not replace that theme.

The tests run locally without launching editors: `npm test` checks the TextMate grammars and `./gradlew test` checks the Java lexer against the same Tara corpus. Open `examples/highlighting` or `examples/inventory-dsl` for visual samples; no server is needed.

The Itrules crown follows the original Itrules artwork and colors, redrawn as clean vector geometry; its original license is bundled as `ITRULES-LICENSE`. Tara uses a compact original geometric rendering inspired by the supplied pintadera reference.

## Plugin branding and distribution

Version 0.1.0 uses the Quassar Q from Site as the plugin logo, with generous padding. VS Code includes a 256×256 PNG on a dark tile so it remains visible on both marketplace backgrounds. JetBrains includes 40×40 vector logos for light and dark themes. The editable vector sources are in `branding/`. Tara and Itrules file icons are independent of the plugin logo.

Install the two packages separately:

- VS Code: Extensions → `…` → **Install from VSIX…**, choose `vscode/quassar-java-sdk-0.1.0.vsix`.
- IntelliJ IDEA / compatible JetBrains IDEs (2026.3+): Settings → Plugins → gear → **Install Plugin from Disk…**, choose `jetbrains/build/distributions/quassar-java-sdk-jetbrains-0.1.0.zip`, then restart if requested. Select the ZIP as-is.

For marketplace distribution, upload the VSIX to the existing `quassar` publisher in Visual Studio Marketplace and upload the ZIP to JetBrains Marketplace. Packaging does not publish to either marketplace; the respective publisher accounts and JetBrains approval are required.

JetBrains keeps Tara and Itrules editors free of diagnostic and spelling underlines; lexical syntax colors remain enabled. This applies only to Quassar file types.
