# ModSwitch

A client-side Fabric mod manager for enabling and disabling mods without manually renaming files in the `mods` directory.

## ✨ Features

- 🔘 Enable and disable Fabric mods
- 🧩 Dependency-aware changes
- 📋 Review required and affected mods before applying changes
- 🔍 Dependency and version validation
- ⚠️ Conflict and compatibility checks
- ⏳ Pending changes applied after Minecraft closes
- 🛡️ Safe file operations
- 🔄 Recovery from interrupted pending operations

## 🎮 How it works

ModSwitch does not modify the contents of your mod JAR files.

Instead, disabled mods are renamed from:

```text
example-mod.jar
```

to:

```text
example-mod.jar.modswitch-disabled
```

When a mod is enabled again, the filename is restored.

Changes that require a restart are stored as pending changes and applied after Minecraft has completely closed.

```text
Change
  ↓
Pending
  ↓
Restart Minecraft
  ↓
Apply filesystem changes
  ↓
Updated mod state
```

## 📦 Installation

1. Install [Fabric Loader](https://fabricmc.net/use/).
2. Install [Fabric API](https://modrinth.com/mod/fabric-api) (required by Mod Menu).
3. Install [Mod Menu](https://modrinth.com/mod/modmenu).
4. Place the ModSwitch JAR into your `mods` folder.
5. Start Minecraft.

## 🧩 Dependencies

ModSwitch currently requires:

- Fabric Loader `>= 0.19.3`
- Minecraft `1.21.11`
- Java `>= 21`
- Fabric API (required by Mod Menu)
- Mod Menu `>= 17.0.0`

## 🔧 Usage

Open ModSwitch from its Mod Menu entry.

Select a mod to view its current state and available actions.

When enabling or disabling a mod, ModSwitch checks its relationships with other mods and may ask you to review:

- required mods
- affected mods
- dependency versions
- conflicts
- compatibility restrictions

Changes are not applied immediately when a restart is required.

## 🐞 Bug Reports

Found a bug?

Please use the [🐞 Bug Report](https://github.com/Redquu/ModSwitch/issues/new?template=bug_report.yml) issue template.

Please include the relevant versions, reproduction steps, expected behavior, actual behavior, and logs.

For issues involving another mod or a modpack, use the [🧩 Compatibility Issue](https://github.com/Redquu/ModSwitch/issues/new?template=compatibility.yml) template.

## ✨ Feature Requests

Have an idea for ModSwitch?

Use the [✨ Feature Request](https://github.com/Redquu/ModSwitch/issues/new?template=feature_request.yml) issue template.

Please explain what you would like to see and why it would be useful.

## 🤝 Contributing

Contributions are welcome.

See [CONTRIBUTING.md](CONTRIBUTING.md) for contribution guidelines.

## 📜 License

ModSwitch is licensed under the MIT License.

See [LICENSE](LICENSE) for the full license text.

## 🔗 Links

- [Modrinth] (https://modrinth.com/mod/modswitch)
- [CurseForge](https://www.curseforge.com/minecraft/mc-mods/modswitch)
- [GitHub Issues](https://github.com/Redquu/ModSwitch/issues)
- [GitHub Repository](https://github.com/Redquu/ModSwitch)
