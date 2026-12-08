/* ANA bridge 1.1
   - keeps the page's Notification API working (native alarms post the reminders)
   - hands the reminder times and today's habit count to the app
   - lets a tapped notification open the right screen */
(function () {
  try {
    if (window.__anaBridgeInstalled) { return; }
    window.__anaBridgeInstalled = true;

    var A = window.ANA || null;

    function call(name) {
      try {
        if (!A || typeof A[name] !== "function") { return null; }
        var args = Array.prototype.slice.call(arguments, 1);
        return A[name].apply(A, args);
      } catch (e) { return null; }
    }

    function safePerm() {
      var s = call("permissionState");
      return (s === "granted" || s === "denied") ? s : "default";
    }

    /* The app schedules and posts the reminders itself, so the page's own
       Notification constructor only needs to exist, not to fire. */
    function AnaNotification(title, options) {}
    Object.defineProperty(AnaNotification, "permission", { get: safePerm, configurable: true });
    AnaNotification.requestPermission = function () {
      return new Promise(function (resolve) {
        window.__anaPermResolve = resolve;
        try { call("requestPermission"); } catch (e) { resolve(safePerm()); return; }
        setTimeout(function () {
          if (window.__anaPermResolve) {
            var r = window.__anaPermResolve;
            window.__anaPermResolve = null;
            r(safePerm());
          }
        }, 60000);
      });
    };
    window.Notification = AnaNotification;

    window.__anaOnPermission = function (state) {
      var r = window.__anaPermResolve;
      window.__anaPermResolve = null;
      if (r) { try { r(state === "granted" ? "granted" : (state || "default")); } catch (e) {} }
      paintStatus();
    };

    function habitTimeEl() { return document.getElementById("habitTime"); }

    function readReminders() {
      var r = {};
      try { r = JSON.parse(localStorage.getItem("ana-reminders") || "{}"); } catch (e) { r = {}; }
      return {
        morning: r.morningTime || "",
        afterWork: r.afterWorkTime || "",
        night: r.nightTime || "",
        habit: localStorage.getItem("ana-habitTime") || ""
      };
    }

    function todayKey() {
      var d = new Date();
      return d.getFullYear() + "-" +
        ("0" + (d.getMonth() + 1)).slice(-2) + "-" +
        ("0" + d.getDate()).slice(-2);
    }

    function syncReminders() { call("setReminders", JSON.stringify(readReminders())); }

    function syncProgress() {
      var key = "ana-checks-" + todayKey();
      var n = 0;
      try { n = (JSON.parse(localStorage.getItem(key) || "[]") || []).length; } catch (e) { n = 0; }
      call("setProgress", todayKey(), n, 7);
    }

    function paintStatus() {
      var el = document.getElementById("notifyStatus");
      if (!el) { return; }
      var p = safePerm();
      if (p === "granted") {
        el.textContent = "الإشعارات مفعّلة. التذكيرات هتوصلك حتى لو التطبيق مقفول.";
      } else if (p === "denied") {
        el.textContent = "الإشعارات مقفولة. افتحها من إعدادات الموبايل ← التطبيقات ← ANA ← الإشعارات.";
      } else {
        el.textContent = "لسه محتاجين إذن الإشعارات من زرار \"تفعيل الإشعارات\".";
      }
    }

    function persistHabitTime() {
      var el = habitTimeEl();
      if (el) { try { localStorage.setItem("ana-habitTime", el.value || ""); } catch (e) {} }
    }

    function wrap(name, after) {
      var orig = window[name];
      if (typeof orig !== "function") { return; }
      window[name] = function () {
        var out;
        try { out = orig.apply(this, arguments); } catch (e) {}
        if (out && typeof out.then === "function") {
          out.then(function () { try { after(); } catch (e) {} },
                   function () { try { after(); } catch (e) {} });
        } else {
          try { after(); } catch (e) {}
        }
        return out;
      };
    }

    document.addEventListener("DOMContentLoaded", function () {
      var ht = habitTimeEl();
      if (ht) {
        try { ht.value = localStorage.getItem("ana-habitTime") || ""; } catch (e) {}
        ht.addEventListener("change", function () { persistHabitTime(); syncReminders(); });
      }
      wrap("saveReminders", function () { persistHabitTime(); syncReminders(); paintStatus(); });
      wrap("enableNotifications", function () { syncReminders(); paintStatus(); });
      wrap("renderTasks", syncProgress);
      syncReminders();
      syncProgress();
      paintStatus();
    });

    /* Called by the app when a notification is tapped. */
    window.anaOpenScreen = function (id) {
      var allowed = { home: 1, me: 1, reminders: 1, review: 1 };
      if (!allowed[id]) { return false; }
      var target = document.getElementById(id);
      if (!target) { return false; }
      var screens = document.querySelectorAll(".screen");
      for (var i = 0; i < screens.length; i++) { screens[i].classList.remove("active"); }
      target.classList.add("active");
      var btns = document.querySelectorAll(".nav button");
      for (var j = 0; j < btns.length; j++) {
        if (btns[j].getAttribute("data-screen") === id) { btns[j].classList.add("active"); }
        else { btns[j].classList.remove("active"); }
      }
      try { window.scrollTo(0, 0); } catch (e) {}
      return true;
    };
  } catch (e) {}
})();
