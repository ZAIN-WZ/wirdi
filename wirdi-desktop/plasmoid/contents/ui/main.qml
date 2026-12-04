import QtQuick
import QtQuick.Layouts
import org.kde.plasma.plasmoid
import org.kde.plasma.plasma5support as Plasma5Support
import org.kde.kirigami as Kirigami

PlasmoidItem {
    id: root

    // أمر أداة التحكّم: نسخة النظام (RPM) أولًا، ثم نسخة المستخدم.
    function ctlCmd(args) {
        return "sh -c 'if [ -x /usr/bin/wirdi-ctl ]; then "
             + "exec /usr/bin/wirdi-ctl " + args + "; "
             + "else exec \"$HOME/.local/share/wirdi-desktop/wirdi-ctl\" " + args + "; fi'"
    }

    property var status: ({})
    property string lastError: ""
    property bool busy: false
    property int page: 0          // 0 = اليوم، 1 = الاقتران

    LayoutMirroring.enabled: Qt.application.layoutDirection === Qt.RightToLeft
    LayoutMirroring.childrenInherit: true

    Plasmoid.icon: "view-calendar-tasks"
    toolTipMainText: "وردي"
    toolTipSubText: root.summaryText()
    toolTipTextFormat: Text.PlainText

    function num(n) { return Number(n || 0) }
    function isOnline() { return (status.connected || "") === "online" }

    function summaryText() {
        var t = num(status.total)
        if (t <= 0)
            return status.paired ? "لا توجد أوراد" : "غير مرتبط بالهاتف"
        var r = num(status.remaining)
        if (r <= 0)
            return "أتممت أوراد اليوم ✓ • السلسلة " + num(status.flame)
        return "بقي " + r + " من " + t + " • السلسلة " + num(status.flame)
    }

    // قراءة الحالة كل ٣ ثوانٍ من خدمة سطح المكتب
    Plasma5Support.DataSource {
        id: poller
        engine: "executable"
        interval: 3000
        connectedSources: [root.ctlCmd("status")]
        onNewData: function (sourceName, data) {
            var out = (data && data["stdout"]) ? data["stdout"] : ""
            if (!out || out.charAt(0) !== "{")
                return
            try {
                root.status = JSON.parse(out)
                root.lastError = ""
            } catch (e) {
                root.lastError = "" + e
            }
        }
    }

    // تنفيذ أمر لمرة واحدة (تعليم/إلغاء/اقتران)
    Plasma5Support.DataSource {
        id: oneShot
        engine: "executable"
        interval: 0
        connectedSources: []
        onNewData: function (sourceName, data) {
            oneShot.disconnectSource(sourceName)
            root.busy = false
            root.refresh()
        }
    }

    function run(cmd) {
        oneShot.connectSource(root.ctlCmd(cmd))
    }

    function setDone(wirdId, done) {
        if (!wirdId)
            return
        busy = true
        run((done ? "set-done " : "set-undone ") + wirdId)
        // تحديث متفائل فوري
        var s = JSON.parse(JSON.stringify(root.status || {}))
        var arr = s.wirds || []
        for (var i = 0; i < arr.length; i++) {
            if (arr[i].id === wirdId && arr[i].done !== done) {
                arr[i].done = done
                s.done = num(s.done) + (done ? 1 : -1)
                s.remaining = Math.max(0, num(s.remaining) + (done ? -1 : 1))
            }
        }
        root.status = s
    }

    function refresh() {
        poller.connectSource(root.ctlCmd("status"))
    }

    compactRepresentation: CompactRepresentation {
        status: root.status
        online: root.isOnline()
        plasmoidItem: root
    }

    fullRepresentation: FullRepresentation {
        status: root.status
        online: root.isOnline()
        busy: root.busy
        page: root.page
        onToggleWird: function (id, done) { root.setDone(id, done) }
        onRefresh: root.refresh()
        onRefreshPairing: root.run("refresh-pairing")
        onUnpair: {
            root.run("unpair")
            root.page = 1
        }
        onShowPairing: root.page = 1
        onShowToday: root.page = 0
    }
}
