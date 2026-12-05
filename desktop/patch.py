#!/usr/bin/env python3
"""Apply NN branding and a first native NN-mod panel to Telegram Desktop."""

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
            f"{path}: expected exactly one patch point, found {count}: {old[:120]!r}"
        )
    path.write_text(content.replace(old, new, 1), encoding="utf-8")


def patch_nn_mod_panel(root: Path) -> None:
    source_file = root / "Telegram/SourceFiles/window/window_main_menu.cpp"
    if not source_file.is_file():
        raise RuntimeError(f"Telegram Desktop main menu source is missing: {source_file}")

    source = source_file.read_text(encoding="utf-8-sig")
    include_anchor = "#include <QtGui/QClipboard>\n"
    includes = [
        "#include <QtCore/QSettings>",
        "#include <QtWidgets/QApplication>",
        "#include <QtWidgets/QCheckBox>",
        "#include <QtWidgets/QDialog>",
        "#include <QtWidgets/QFrame>",
        "#include <QtWidgets/QLabel>",
        "#include <QtWidgets/QMessageBox>",
        "#include <QtWidgets/QPushButton>",
        "#include <QtWidgets/QSlider>",
        "#include <QtWidgets/QVBoxLayout>",
    ]
    if include_anchor not in source:
        raise RuntimeError("Could not find Qt include insertion point in window_main_menu.cpp.")
    missing = [line for line in includes if line not in source]
    if missing:
        source = source.replace(
            include_anchor,
            include_anchor + "\n" + "\n".join(missing) + "\n",
            1,
        )

    helper_anchor = "} // namespace\n\nclass MainMenu::ToggleAccountsButton final"
    helper_marker = "// NN_MOD_DIALOG_BEGIN"
    helper = r'''
// NN_MOD_DIALOG_BEGIN
void ShowNNModDialog(QWidget *parent) {
    auto prefs = QSettings(QStringLiteral("NN"), QStringLiteral("NNDesktop"));
    const auto smoothEnabled = prefs.value(QStringLiteral("smoothAnimations"), true).toBool();
    QApplication::setEffectEnabled(Qt::UI_AnimateMenu, smoothEnabled);
    QApplication::setEffectEnabled(Qt::UI_FadeMenu, smoothEnabled);

    QDialog dialog(parent);
    dialog.setWindowTitle(QStringLiteral("NN Mod"));
    dialog.setMinimumWidth(440);
    dialog.setModal(true);
    dialog.setStyleSheet(QString::fromUtf8(R"(
        QDialog {
            background: #101827;
            color: #F5F7FF;
        }
        QLabel {
            color: #F5F7FF;
            background: transparent;
        }
        QFrame#ownerGlass {
            background: rgba(145, 174, 220, 42);
            border: 1px solid rgba(220, 232, 255, 95);
            border-radius: 18px;
        }
        QFrame#sectionCard {
            background: #1A2638;
            border: 1px solid #2B3B53;
            border-radius: 14px;
        }
        QCheckBox {
            color: #EDF3FF;
            spacing: 9px;
            padding: 5px;
        }
        QPushButton {
            color: #FFFFFF;
            background: #315D9D;
            border: 1px solid #547DB7;
            border-radius: 10px;
            padding: 10px 14px;
            min-height: 20px;
        }
        QPushButton:hover { background: #3D70B8; }
        QPushButton:disabled {
            color: #8995A8;
            background: #263246;
            border-color: #34445C;
        }
        QSlider::groove:horizontal {
            height: 6px;
            background: #34445C;
            border-radius: 3px;
        }
        QSlider::handle:horizontal {
            width: 16px;
            margin: -5px 0;
            border-radius: 8px;
            background: #A9CCFF;
        }
    )"));

    auto layout = new QVBoxLayout(&dialog);
    layout->setContentsMargins(22, 20, 22, 20);
    layout->setSpacing(12);

    auto title = new QLabel(QStringLiteral("NN MOD"), &dialog);
    title->setStyleSheet(QStringLiteral("font-size: 23px; font-weight: 800; letter-spacing: 2px;"));
    layout->addWidget(title);

    auto subtitle = new QLabel(
        QStringLiteral("Дополнительные настройки и визуальные функции для Telegram Desktop."),
        &dialog);
    subtitle->setWordWrap(true);
    subtitle->setStyleSheet(QStringLiteral("color: #AAB8CC; font-size: 12px;"));
    layout->addWidget(subtitle);

    auto ownerCard = new QFrame(&dialog);
    ownerCard->setObjectName(QStringLiteral("ownerGlass"));
    auto ownerLayout = new QVBoxLayout(ownerCard);
    ownerLayout->setContentsMargins(16, 13, 16, 13);
    ownerLayout->setSpacing(5);
    auto ownerTitle = new QLabel(QStringLiteral("OWNER  ·  +888 888 000 001"), ownerCard);
    ownerTitle->setStyleSheet(QStringLiteral("font-size: 16px; font-weight: 800; color: #FFFFFF;"));
    auto ownerNote = new QLabel(
        QStringLiteral("Предпросмотр эксклюзивной стеклянной плашки. Реальная роль OWNER появится после подключения и проверки NN-сервера."),
        ownerCard);
    ownerNote->setWordWrap(true);
    ownerNote->setStyleSheet(QStringLiteral("color: #D7E4F8; font-size: 11px;"));
    ownerLayout->addWidget(ownerTitle);
    ownerLayout->addWidget(ownerNote);
    layout->addWidget(ownerCard);

    auto settingsCard = new QFrame(&dialog);
    settingsCard->setObjectName(QStringLiteral("sectionCard"));
    auto settingsLayout = new QVBoxLayout(settingsCard);
    settingsLayout->setContentsMargins(14, 12, 14, 12);
    settingsLayout->setSpacing(8);

    auto settingsTitle = new QLabel(QStringLiteral("Внешний вид"), settingsCard);
    settingsTitle->setStyleSheet(QStringLiteral("font-size: 15px; font-weight: 700;"));
    settingsLayout->addWidget(settingsTitle);

    auto smooth = new QCheckBox(QStringLiteral("Плавные эффекты меню"), settingsCard);
    smooth->setChecked(smoothEnabled);
    settingsLayout->addWidget(smooth);
    QObject::connect(smooth, &QCheckBox::toggled, &dialog, [&prefs](bool enabled) {
        prefs.setValue(QStringLiteral("smoothAnimations"), enabled);
        QApplication::setEffectEnabled(Qt::UI_AnimateMenu, enabled);
        QApplication::setEffectEnabled(Qt::UI_FadeMenu, enabled);
    });

    auto localMark = new QCheckBox(QStringLiteral("Показывать отметку NN в этом клиенте"), settingsCard);
    localMark->setChecked(prefs.value(QStringLiteral("showLocalNNMark"), true).toBool());
    settingsLayout->addWidget(localMark);
    QObject::connect(localMark, &QCheckBox::toggled, &dialog, [&prefs](bool enabled) {
        prefs.setValue(QStringLiteral("showLocalNNMark"), enabled);
    });

    auto durationTitle = new QLabel(QStringLiteral("Длительность будущих эффектов NN"), settingsCard);
    durationTitle->setStyleSheet(QStringLiteral("color: #AAB8CC; font-size: 11px;"));
    settingsLayout->addWidget(durationTitle);
    auto durationValue = new QLabel(settingsCard);
    auto duration = new QSlider(Qt::Horizontal, settingsCard);
    duration->setRange(100, 600);
    duration->setValue(prefs.value(QStringLiteral("animationDurationMs"), 320).toInt());
    durationValue->setText(QString::number(duration->value()) + QStringLiteral(" мс"));
    settingsLayout->addWidget(durationValue);
    settingsLayout->addWidget(duration);
    QObject::connect(duration, &QSlider::valueChanged, &dialog, [&prefs, durationValue](int value) {
        prefs.setValue(QStringLiteral("animationDurationMs"), value);
        durationValue->setText(QString::number(value) + QStringLiteral(" мс"));
    });
    layout->addWidget(settingsCard);

    auto giftsButton = new QPushButton(QStringLiteral("Подарки NN · демонстрация"), &dialog);
    layout->addWidget(giftsButton);
    QObject::connect(giftsButton, &QPushButton::clicked, &dialog, [&dialog] {
        QMessageBox::information(
            &dialog,
            QStringLiteral("Подарки NN"),
            QStringLiteral("Это визуальные макеты. Они не отправляются в Telegram, не являются покупками и не списывают деньги."));
    });

    auto socksButton = new QPushButton(QStringLiteral("Открыть NFT-гардероб · демо"), &dialog);
    layout->addWidget(socksButton);
    QObject::connect(socksButton, &QPushButton::clicked, &dialog, [&dialog] {
        QMessageBox::information(
            &dialog,
            QStringLiteral("NFT-гардероб NN"),
            QStringLiteral("В демо обычным пользователям доступен только макет «Носки NN». Полная коллекция OWNER будет открываться после серверной проверки роли. Никаких блокчейн-токенов или покупок здесь нет."));
    });

    auto adminButton = new QPushButton(QStringLiteral("Админ-панель OWNER · сервер не подключён"), &dialog);
    adminButton->setEnabled(false);
    adminButton->setToolTip(QStringLiteral("Нужен NN-сервер с безопасной проверкой роли владельца."));
    layout->addWidget(adminButton);

    auto status = new QLabel(
        QStringLiteral("Статус NN: локальный режим. Общий список пользователей мода, синхронизация ролей и выдача уникального ID пока не подключены."),
        &dialog);
    status->setWordWrap(true);
    status->setStyleSheet(QStringLiteral("color: #AAB8CC; font-size: 11px;"));
    layout->addWidget(status);

    auto close = new QPushButton(QStringLiteral("Готово"), &dialog);
    layout->addWidget(close);
    QObject::connect(close, &QPushButton::clicked, &dialog, &QDialog::accept);

    dialog.resize(480, 640);
    dialog.exec();
}
// NN_MOD_DIALOG_END
'''
    if helper_marker not in source:
        if helper_anchor not in source:
            raise RuntimeError("Could not find NN dialog insertion point in window_main_menu.cpp.")
        source = source.replace(
            helper_anchor,
            helper + "\n\n" + helper_anchor,
            1,
        )

    menu_anchor = '\taddAction(\n\t\ttr::lng_menu_settings(),\n'
    menu_action = '''\taddAction(
\t\trpl::single(u"NN Mod"_q),
\t\t{ &st::menuIconSettings }
\t)->setClickedCallback([=] {
\t\tShowNNModDialog(this);
\t});
'''
    if 'rpl::single(u"NN Mod"_q)' not in source:
        if menu_anchor not in source:
            raise RuntimeError("Could not find main menu insertion point for NN Mod.")
        source = source.replace(menu_anchor, menu_action + menu_anchor, 1)

    source_file.write_text(source, encoding="utf-8")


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

    # Keep NN separate from Telegram Desktop and preserve Telegram upstream notices.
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

    # Windows file properties clearly identify this as an unofficial NN mod.
    replace_once(win_resource, 'VALUE "CompanyName", "Telegram FZ-LLC"',
                 'VALUE "CompanyName", "NN Community"')
    replace_once(win_resource, 'VALUE "FileDescription", "Telegram Desktop"',
                 'VALUE "FileDescription", "NN Telegram Mod (Unofficial)"')
    replace_once(win_resource, 'VALUE "ProductName", "Telegram Desktop"',
                 'VALUE "ProductName", "NN Telegram Mod"')

    patch_nn_mod_panel(root)

    print("NN Telegram Desktop mod panel applied.")
    print("Executable: NN.exe")
    print("Local settings and demo cosmetics are enabled; online NN roles require the NN backend.")


if __name__ == "__main__":
    main()
