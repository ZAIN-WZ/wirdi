import QtQuick
import QtQuick.Layouts
import org.kde.kirigami as Kirigami

/*
 * شريط «وردي» في لوحة KDE — بأسلوب أداة الأذان:
 * عمودان بفاصل رفيع، بلا خلفية ولا أيقونة.
 *
 * التسميات والقيم موضوعة في خلايا بارتفاع ثابت، لذا تبقى
 * محاذاة العمودين مضبوطة مهما اختلفت الحروف أو الرموز.
 * النص أكبر من مساحة الأيقونة (30px) لكنه يستفيد من هامش
 * اللوحة العلوي والسفلي، فلا يزيد حجم الأداة نفسها.
 */
Item {
    id: root

    property var status: ({})
    property bool online: false
    property var plasmoidItem: null

    readonly property int total: Number(status.total || 0)
    readonly property int remaining: Number(status.remaining || 0)
    readonly property int flame: Number(status.flame || 0)
    readonly property bool allDone: total > 0 && remaining <= 0
    readonly property bool empty: total <= 0

    // خطّان واضحان: تسمية صغيرة وقيمة كبيرة.
    readonly property int labelPixel: 13
    readonly property int valuePixel: 22
    readonly property int offlinePixel: 16

    FontMetrics {
        id: labelMetrics
        font.family: "DejaVu Sans"
        font.pixelSize: root.labelPixel
        font.weight: Font.Medium
    }
    FontMetrics {
        id: valueMetrics
        font.family: "DejaVu Sans"
        font.pixelSize: root.valuePixel
        font.weight: Font.Bold
    }

    readonly property int labelH: Math.ceil(labelMetrics.height)
    readonly property int valueH: Math.ceil(valueMetrics.height)

    readonly property string remLabel: !online ? "الهاتف"
                                          : (empty ? "الأوراد"
                                                   : (allDone ? "اتممت" : "الباقي"))
    readonly property string remValue: !online ? "غير متصل"
                                         : (empty ? "—"
                                                  : (allDone ? String(total) : String(remaining)))
    readonly property color remColor: !online ? Kirigami.Theme.negativeTextColor
                                       : allDone ? Kirigami.Theme.positiveTextColor
                                       : Kirigami.Theme.textColor

    implicitWidth: row.implicitWidth + 4
    implicitHeight: 30
    Layout.minimumWidth: implicitWidth
    Layout.preferredWidth: implicitWidth
    Layout.minimumHeight: 30
    Layout.preferredHeight: 30

    Row {
        id: row
        anchors.centerIn: parent
        spacing: 6

        // العمود الأيمن: الباقي
        Column {
            spacing: 0
            width: Math.max(remLabelText.implicitWidth, remValueText.implicitWidth)

            Item {
                width: parent.width
                height: root.labelH
                Text {
                    id: remLabelText
                    anchors.centerIn: parent
                    text: root.remLabel
                    font.family: "DejaVu Sans"
                    font.pixelSize: root.labelPixel
                    font.weight: Font.Medium
                    color: Kirigami.Theme.textColor
                }
            }
            Item {
                width: parent.width
                height: root.valueH
                Text {
                    id: remValueText
                    anchors.centerIn: parent
                    text: root.remValue
                    font.family: "DejaVu Sans"
                    font.pixelSize: root.online ? root.valuePixel : root.offlinePixel
                    font.bold: true
                    color: root.remColor
                }
            }
        }

        // فاصل رفيع بين العمودين
        Rectangle {
            width: 1
            height: root.labelH + root.valueH - 10
            anchors.verticalCenter: parent.verticalCenter
            color: Kirigami.Theme.textColor
            opacity: 0.35
        }

        // العمود الأيسر: السلسلة
        Column {
            spacing: 0
            width: Math.max(streakLabel.implicitWidth, streakRow.implicitWidth)

            Item {
                width: parent.width
                height: root.labelH
                Text {
                    id: streakLabel
                    anchors.centerIn: parent
                    text: "السلسلة"
                    font.family: "DejaVu Sans"
                    font.pixelSize: root.labelPixel
                    font.weight: Font.Medium
                    color: Kirigami.Theme.textColor
                }
            }
            Item {
                width: parent.width
                height: root.valueH
                RowLayout {
                    id: streakRow
                    anchors.centerIn: parent
                    spacing: 1

                    Text {
                        text: String(root.flame)
                        font.family: "DejaVu Sans"
                        font.pixelSize: root.valuePixel
                        font.bold: true
                        color: Kirigami.Theme.textColor
                        Layout.alignment: Qt.AlignVCenter
                    }
                    Text {
                        text: "🔥"
                        font.pixelSize: Math.round(root.valuePixel * 0.72)
                        Layout.alignment: Qt.AlignVCenter
                    }
                }
            }
        }
    }

    MouseArea {
        anchors.fill: parent
        hoverEnabled: true
        cursorShape: Qt.PointingHandCursor
        onClicked: {
            if (root.plasmoidItem)
                root.plasmoidItem.expanded = !root.plasmoidItem.expanded
        }
    }
}
