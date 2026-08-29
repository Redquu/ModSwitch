# Contributing to ModSwitch

Thanks for your interest in contributing to ModSwitch! ❤️

Whether you found a bug, have an idea, or want to improve the code,
every contribution is welcome.

## 🐞 Bug Reports

Found a bug?

Please use the **🐞 Bug Report** issue template.

Include as much useful information as possible, especially:

- Minecraft version
- ModSwitch version
- Fabric Loader version
- Fabric API version
- Java version
- steps to reproduce the problem
- expected behavior
- actual behavior
- relevant logs

Please search existing issues before creating a new one.

## 🧩 Compatibility Issues

Having a problem involving another mod or a modpack?

Please use the **🧩 Compatibility Issue** template.

Include the versions of the mods involved and, when possible,
test whether the problem still occurs with a minimal setup.

## ✨ Feature Requests

Have an idea for ModSwitch?

Please use the **✨ Feature Request** template.

Explain:

- what you would like to see
- what problem it would solve
- why you think it would be useful

You do not need to know how the feature should be implemented.

## 🔧 Pull Requests

Pull requests are welcome.

Before submitting one:

- keep the changes focused
- explain what was changed and why
- test the affected functionality
- avoid unrelated changes
- make sure the project still builds successfully

For larger changes, opening an issue first can help discuss the idea
before implementation.

## 🧪 Testing

When changing functionality related to mod dependencies, file operations,
pending changes, or the restart helper, please test the affected workflow
carefully.

In particular, changes should not silently break:

- enabling mods
- disabling mods
- pending changes
- cancelling pending changes
- dependency validation
- `provides` handling
- restart/recovery behavior

## 📜 License

By contributing to ModSwitch, you agree that your contributions will be
licensed under the same **MIT License** as the project.
