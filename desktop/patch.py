#!/usr/bin/env python3
"""Apply a small, isolated NN branding layer to a fresh Telegram Desktop checkout.

The script changes the executable/app identity only. It does not alter Telegram
authentication, account security, or protocol behavior.
"""
from __future__ import annotations

import sys
from pathlib import Path


def replace_once(path: Path, old: str, new: str) -> None:
    content = path.read_text(encoding="utf-8-sig")
    if new in content:
        return
    count = content.count(old)
    if count != 1:
        raise RuntimeError(
            f"{path}: expected exactly one branding target, found {count}: {old!r}"
        )
    path.write_text(content.replace(old, new, 1), encoding="utf-8")


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: python desktop/patch.py <tdesktop-source-directory>")

    root = Path(sys.argv[1]).resolve()
    cmake = root / "Telegram/CMakeLists.txt"
    launcher = root / "Telegram/SourceFiles/core/launcher.cpp"
    app_user_model = root / "Telegram/SourceFiles/platform/win/windows_app_user_model_id.cpp"
    win_resource = root / "Telegram/Resources/winrc/Telegram.rc"

    for file in (cmake, launcher, app_user_model, win_resource):
        if not file.is_file():
            raise RuntimeError(f"Required Telegram Desktop source file is missing: {file}")

    # Produce NN.exe and a separate application identity/profile namespace.
    replace_once(cmake, 'set(bundle_identifier "com.tdesktop.Telegram")',
                 'set(bundle_identifier "com.bgf09.nn.desktop")')
    replace_once(cmake, 'set(output_name "Telegram")',
                 'set(output_name "NN")')
    replace_once(launcher, 'QApplication::setApplicationName(u"TelegramDesktop"_q);',
                 'QApplication::setApplicationName(u"NNDesktop"_q);')
    replace_once(app_user_model, 'L"Telegram.TelegramDesktop.Store"',
                 'L"NN.NovaNetwork.Store"')
    replace_once(app_user_model, 'L"Telegram.TelegramDesktop"',
                 'L"NN.NovaNetwork"')

    # Windows file properties clearly identify this as an unofficial NN build.
    replace_once(win_resource, 'VALUE "CompanyName", "Telegram FZ-LLC"',
                 'VALUE "CompanyName", "NN Community"')
    replace_once(win_resource, 'VALUE "FileDescription", "Telegram Desktop"',
                 'VALUE "FileDescription", "NN Desktop (Unofficial)"')
    replace_once(win_resource, 'VALUE "ProductName", "Telegram Desktop"',
                 'VALUE "ProductName", "NN Desktop"')

    print("NN Desktop branding applied.")
    print("Executable: NN.exe")
    print("Application data identity: NNDesktop (kept separate from Telegram Desktop).")


if __name__ == "__main__":
    main()
