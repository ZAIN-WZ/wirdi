import QtQuick
import QtQuick.Layouts
import QtQuick.Controls as QQC2
import org.kde.kirigami as Kirigami
import org.kde.plasma.components as PlasmaComponents3

Item {
    id: full

    property var status: ({})
    property bool online: false
    property bool busy: false
    property int page: 0

    signal toggleWird(string wirdId, bool done)
    signal refresh()
    signal refreshPairing()
    signal unpair()
    signal showPairing()
    signal showToday()

    readonly property int total: Number(status.total || 0)
    readonly property int done: Number(status.done || 0)
    readonly property int remaining: Number(status.remaining || 0)
    readonly property int flame: Number(status.flame || 0)
    readonly property var wirds: status.wirds || []
    readonly property bool paired: status.paired === true
    readonly property string quote: status.quote || ""
    readonly property string quoteRef: status.quoteRef || ""

    implicitWidth: Kirigami.Units.gridUnit * 24
    implicitHeight: Kirigami.Units.gridUnit * 34
    Layout.preferredWidth: implicitWidth
    Layout.preferredHeight: implicitHeight

    ColumnLayout {
        anchors.fill: parent
        anchors.margins: Math.max(6, Kirigami.Units.smallSpacing)
        spacing: Kirigami.Units.smallSpacing

        // ------------------------------------------------ الرأس
        RowLayout {
            objectName: "headerRow"
            Layout.fillWidth: true
            spacing: Kirigami.Units.smallSpacing

            Kirigami.Icon {
                objectName: "headerIcon"
                source: "view-calendar-tasks"
                implicitWidth: Kirigami.Units.iconSizes.smallMedium
                implicitHeight: implicitWidth
                color: Kirigami.Theme.highlightColor
            }

            ColumnLayout {
                Layout.fillWidth: true
                spacing: 0
                Text {
                    objectName: "titleText"
                    text: "وردي"
                    font.bold: true
                    font.pointSize: Kirigami.Theme.defaultFont.pointSize + 1
                    color: Kirigami.Theme.textColor
                }
                Text {
                    objectName: "gregText"
                    Layout.fillWidth: true
                    visible: !!full.status.gregorian
                    text: full.status.gregorian || ""
                    elide: Text.ElideRight
                    font.pointSize: Kirigami.Theme.smallFont.pointSize - 1
                    color: Kirigami.Theme.disabledTextColor
                }
                Text {
                    Layout.fillWidth: true
                    visible: !!full.status.hijri
                    text: full.status.hijri || ""
                    elide: Text.ElideRight
                    font.pointSize: Kirigami.Theme.smallFont.pointSize - 1
                    color: Kirigami.Theme.disabledTextColor
                }
            }

            // شارة الاتصال
            Rectangle {
                radius: height / 2
                implicitWidth: chipText.implicitWidth + Kirigami.Units.smallSpacing * 2
                implicitHeight: chipText.implicitHeight + Kirigami.Units.smallSpacing
                color: full.online
                       ? Qt.rgba(Kirigami.Theme.positiveTextColor.r,
                                 Kirigami.Theme.positiveTextColor.g,
                                 Kirigami.Theme.positiveTextColor.b, 0.18)
                       : Qt.rgba(Kirigami.Theme.neutralTextColor.r,
                                 Kirigami.Theme.neutralTextColor.g,
                                 Kirigami.Theme.neutralTextColor.b, 0.18)
                Text {
                    id: chipText
                    anchors.centerIn: parent
                    text: full.online ? "متصل" : (full.paired ? "بانتظار الهاتف" : "غير مرتبط")
                    font.pointSize: Kirigami.Theme.smallFont.pointSize - 1
                    font.bold: true
                    color: full.online ? Kirigami.Theme.positiveTextColor
                                       : Kirigami.Theme.disabledTextColor
                }
            }
        }

        Rectangle {
            Layout.fillWidth: true
            implicitHeight: 1
            color: Qt.rgba(Kirigami.Theme.textColor.r,
                           Kirigami.Theme.textColor.g,
                           Kirigami.Theme.textColor.b, 0.12)
        }

        // ------------------------------------------------ اليوم
        ColumnLayout {
            Layout.fillWidth: true
            Layout.fillHeight: true
            visible: full.page === 0
            spacing: Kirigami.Units.smallSpacing

            // الاقتباس التحفيزي
            Rectangle {
                Layout.fillWidth: true
                visible: full.quote.length > 0
                implicitHeight: quoteColumn.implicitHeight + Kirigami.Units.smallSpacing * 2
                radius: Kirigami.Units.smallSpacing
                color: Qt.rgba(Kirigami.Theme.highlightColor.r,
                               Kirigami.Theme.highlightColor.g,
                               Kirigami.Theme.highlightColor.b, 0.10)

                Rectangle {
                    anchors.right: parent.right
                    anchors.top: parent.top
                    anchors.bottom: parent.bottom
                    width: 3
                    radius: 1.5
                    color: Kirigami.Theme.highlightColor
                }

                ColumnLayout {
                    id: quoteColumn
                    anchors.fill: parent
                    anchors.margins: Kirigami.Units.smallSpacing
                    spacing: 2

                    Text {
                        Layout.fillWidth: true
                        text: full.quote
                        wrapMode: Text.WordWrap
                        horizontalAlignment: Text.AlignRight
                        textFormat: Text.PlainText
                        font.pointSize: Kirigami.Theme.defaultFont.pointSize + 1
                        color: Kirigami.Theme.textColor
                    }
                    Text {
                        Layout.fillWidth: true
                        visible: full.quoteRef.length > 0
                        text: full.quoteRef
                        horizontalAlignment: Text.AlignLeft
                        font.pointSize: Kirigami.Theme.smallFont.pointSize - 1
                        color: Kirigami.Theme.disabledTextColor
                    }
                }
            }

            // الملخّص
            RowLayout {
                Layout.fillWidth: true
                spacing: Kirigami.Units.largeSpacing

                ColumnLayout {
                    Layout.fillWidth: true
                    spacing: 2
                    Text {
                        Layout.fillWidth: true
                        text: !full.paired ? "اربط هاتفك للبدء"
                            : full.total <= 0 ? "لا توجد أوراد بعد"
                            : (full.remaining <= 0 ? "أتممت أوراد اليوم ✓"
                                                   : (full.remaining === 1 ? "بقي ورد واحد"
                                                                           : "بقي " + full.remaining + " أوراد"))
                        font.bold: true
                        font.pointSize: Kirigami.Theme.defaultFont.pointSize + 3
                        color: (full.total > 0 && full.remaining <= 0)
                               ? Kirigami.Theme.positiveTextColor
                               : Kirigami.Theme.textColor
                        elide: Text.ElideRight
                    }
                    Text {
                        text: !full.paired ? "من الإعدادات ← المزامنة مع الكمبيوتر"
                            : full.total <= 0 ? "أضف أورادك من الهاتف"
                            : "أنجزت " + full.done + " من " + full.total
                        font.pointSize: Kirigami.Theme.smallFont.pointSize
                        color: Kirigami.Theme.disabledTextColor
                    }
                }

                // السلسلة
                Rectangle {
                    visible: full.flame > 0
                    radius: Kirigami.Units.smallSpacing
                    implicitWidth: flameRow.implicitWidth + Kirigami.Units.smallSpacing * 2
                    implicitHeight: flameRow.implicitHeight + Kirigami.Units.smallSpacing
                    color: Qt.rgba(0.71, 0.40, 0.11, 0.16)
                    RowLayout {
                        id: flameRow
                        anchors.centerIn: parent
                        spacing: 4
                        Text { text: "🔥"; font.pointSize: Kirigami.Theme.defaultFont.pointSize }
                        Text {
                            text: "السلسلة " + full.flame
                            font.bold: true
                            font.pointSize: Kirigami.Theme.smallFont.pointSize
                            color: "#C77B2E"
                        }
                    }
                }
            }

            // شريط التقدّم
            Rectangle {
                Layout.fillWidth: true
                implicitHeight: 8
                radius: height / 2
                color: Qt.rgba(Kirigami.Theme.textColor.r,
                               Kirigami.Theme.textColor.g,
                               Kirigami.Theme.textColor.b, 0.12)
                Rectangle {
                    width: full.total <= 0 ? 0
                           : parent.width * Math.max(0, Math.min(1, full.done / full.total))
                    height: parent.height
                    radius: parent.radius
                    color: full.remaining <= 0 && full.total > 0
                           ? Kirigami.Theme.positiveTextColor
                           : Kirigami.Theme.highlightColor
                    Behavior on width { NumberAnimation { duration: 220 } }
                }
            }

            // قائمة الأوراد
            QQC2.ScrollView {
                Layout.fillWidth: true
                Layout.fillHeight: true
                clip: true
                QQC2.ScrollBar.horizontal.policy: QQC2.ScrollBar.AlwaysOff

                ListView {
                    id: list
                    model: full.wirds
                    spacing: Kirigami.Units.smallSpacing
                    boundsBehavior: Flickable.StopAtBounds

                    delegate: Rectangle {
                        required property var modelData
                        width: list.width
                        implicitHeight: rowContent.implicitHeight + Kirigami.Units.smallSpacing * 2
                        radius: Kirigami.Units.smallSpacing
                        color: rowHover.hovered
                               ? Qt.rgba(Kirigami.Theme.textColor.r,
                                         Kirigami.Theme.textColor.g,
                                         Kirigami.Theme.textColor.b, 0.06)
                               : Qt.rgba(Kirigami.Theme.textColor.r,
                                         Kirigami.Theme.textColor.g,
                                         Kirigami.Theme.textColor.b, 0.03)

                        HoverHandler { id: rowHover }

                        RowLayout {
                            id: rowContent
                            anchors.fill: parent
                            anchors.margins: Kirigami.Units.smallSpacing
                            spacing: Kirigami.Units.smallSpacing

                            PlasmaComponents3.CheckBox {
                                checked: modelData.done === true
                                enabled: !full.busy && full.paired
                                onClicked: full.toggleWird(modelData.id, modelData.done !== true)
                            }

                            ColumnLayout {
                                Layout.fillWidth: true
                                spacing: 1
                                Text {
                                    Layout.fillWidth: true
                                    text: modelData.name || "ورد"
                                    font.bold: true
                                    elide: Text.ElideRight
                                    color: modelData.done ? Kirigami.Theme.disabledTextColor
                                                          : Kirigami.Theme.textColor
                                }
                                Text {
                                    Layout.fillWidth: true
                                    visible: text.length > 0
                                    text: subtitle(modelData)
                                    elide: Text.ElideRight
                                    font.pointSize: Kirigami.Theme.smallFont.pointSize
                                    color: Kirigami.Theme.disabledTextColor
                                }
                            }
                        }

                        function subtitle(w) {
                            if (!w) return ""
                            if (w.kind === "quran") {
                                var mode = (w.quranMode === "hifz") ? "حفظ" : "قراءة"
                                var rng = w.range || ""
                                return "قرآن • " + mode + (rng ? " • " + rng : "")
                            }
                            return "العدد المطلوب: " + Number(w.count || 1) + " مرة"
                        }
                    }
                }
            }
        }

        // ------------------------------------------------ الاقتران
        ColumnLayout {
            Layout.fillWidth: true
            Layout.fillHeight: true
            visible: full.page === 1
            spacing: Kirigami.Units.smallSpacing

            Text {
                Layout.fillWidth: true
                visible: !full.paired
                text: "من تطبيق الهاتف: الإعدادات ← المزامنة مع الكمبيوتر ← ربط الكمبيوتر."
                wrapMode: Text.WordWrap
                horizontalAlignment: Text.AlignRight
                font.pointSize: Kirigami.Theme.smallFont.pointSize
                color: Kirigami.Theme.disabledTextColor
            }

            // رمز الاقتران
            Rectangle {
                Layout.fillWidth: true
                Layout.fillHeight: true
                visible: !full.paired
                radius: Kirigami.Units.smallSpacing
                color: Qt.rgba(Kirigami.Theme.highlightColor.r,
                               Kirigami.Theme.highlightColor.g,
                               Kirigami.Theme.highlightColor.b, 0.08)

                ColumnLayout {
                    anchors.centerIn: parent
                    width: parent.width - Kirigami.Units.largeSpacing * 2
                    spacing: Kirigami.Units.smallSpacing

                    Text {
                        Layout.fillWidth: true
                        text: "ابحث عن الكمبيوتر داخل التطبيق ثم اختره، وأدخل هذا الرمز:"
                        wrapMode: Text.WordWrap
                        horizontalAlignment: Text.AlignRight
                        font.pointSize: Kirigami.Theme.smallFont.pointSize
                        color: Kirigami.Theme.disabledTextColor
                    }
                    Text {
                        Layout.alignment: Qt.AlignHCenter
                        Layout.topMargin: Kirigami.Units.smallSpacing
                        text: full.status.pairing_code || "------"
                        font.bold: true
                        font.pointSize: Kirigami.Theme.defaultFont.pointSize + 12
                        font.letterSpacing: 8
                        color: Kirigami.Theme.highlightColor
                    }
                    Text {
                        Layout.alignment: Qt.AlignHCenter
                        Layout.topMargin: Kirigami.Units.smallSpacing
                        visible: !!full.status.desktop_ip
                        text: "عنوان الكمبيوتر: " + (full.status.desktop_ip || "")
                              + (full.status.pair_port ? ":" + full.status.pair_port : "")
                        font.pointSize: Kirigami.Theme.smallFont.pointSize - 1
                        color: Kirigami.Theme.disabledTextColor
                    }
                    Text {
                        Layout.alignment: Qt.AlignHCenter
                        text: "يتغيّر الرمز تلقائيًا كل ١٠ دقائق"
                        font.pointSize: Kirigami.Theme.smallFont.pointSize - 1
                        color: Kirigami.Theme.disabledTextColor
                    }
                }
            }

            // حالة الاقتران
            Rectangle {
                Layout.fillWidth: true
                visible: full.paired
                implicitHeight: pairedColumn.implicitHeight + Kirigami.Units.largeSpacing
                radius: Kirigami.Units.smallSpacing
                color: Qt.rgba(Kirigami.Theme.positiveTextColor.r,
                               Kirigami.Theme.positiveTextColor.g,
                               Kirigami.Theme.positiveTextColor.b, 0.12)

                ColumnLayout {
                    id: pairedColumn
                    anchors.fill: parent
                    anchors.margins: Kirigami.Units.largeSpacing
                    spacing: 2

                    Text {
                        Layout.alignment: Qt.AlignHCenter
                        text: "مرتبط بـ " + (full.status.phone_name || "هاتفك")
                        font.bold: true
                        color: Kirigami.Theme.positiveTextColor
                    }
                    Text {
                        Layout.alignment: Qt.AlignHCenter
                        text: full.online ? "المزامنة تعمل الآن" : "بانتظار اتصال الهاتف على نفس الشبكة"
                        font.pointSize: Kirigami.Theme.smallFont.pointSize
                        color: Kirigami.Theme.disabledTextColor
                    }
                }
            }

            RowLayout {
                Layout.fillWidth: true
                Layout.alignment: Qt.AlignBottom
                spacing: Kirigami.Units.smallSpacing

                PlasmaComponents3.Button {
                    Layout.fillWidth: true
                    icon.name: "view-refresh"
                    text: full.paired ? "إعادة الاقتران" : "رمز جديد"
                    onClicked: full.refreshPairing()
                }

                PlasmaComponents3.Button {
                    Layout.fillWidth: true
                    visible: full.paired
                    icon.name: "edit-delete"
                    text: "إلغاء الربط"
                    onClicked: full.unpair()
                }
            }
        }

        // ------------------------------------------------ التذييل
        Rectangle {
            Layout.fillWidth: true
            implicitHeight: 1
            color: Qt.rgba(Kirigami.Theme.textColor.r,
                           Kirigami.Theme.textColor.g,
                           Kirigami.Theme.textColor.b, 0.12)
        }

        RowLayout {
            Layout.fillWidth: true
            spacing: Kirigami.Units.smallSpacing

            Text {
                Layout.fillWidth: true
                text: {
                    if (!full.paired)
                        return "غير مرتبط — افتح الاقتران"
                    if (!full.online)
                        return "بانتظار الهاتف على نفس شبكة Wi-Fi"
                    if (Number(full.status.pending || 0) > 0)
                        return Number(full.status.pending) + " تعليمات في الانتظار"
                    return "التعديلات تُطبَّق على الهاتف فورًا"
                }
                elide: Text.ElideRight
                font.pointSize: Kirigami.Theme.smallFont.pointSize
                color: Kirigami.Theme.disabledTextColor
            }

            PlasmaComponents3.Button {
                visible: full.page === 0
                icon.name: "network-connect"
                text: full.paired ? "الاقتران" : "ربط"
                onClicked: full.showPairing()
            }

            PlasmaComponents3.Button {
                visible: full.page === 1
                icon.name: "go-home"
                text: "الأوراد"
                onClicked: full.showToday()
            }

            PlasmaComponents3.Button {
                visible: full.page === 0
                icon.name: "view-refresh"
                text: "تحديث"
                onClicked: full.refresh()
            }
        }
    }
}
