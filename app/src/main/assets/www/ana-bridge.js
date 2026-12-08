/* ANA WebView bridge: gives the bundled page a working Notification API.
   Android WebView has none, so the page's reminder screen would otherwise
   report "المتصفح لا يدعم الإشعارات". Notifications are posted by the app
   while it is running; nothing fires once the app is closed. */
(function () {
  try {
    if (!window.ANA || window.__anaBridgeInstalled) { return; }
    function AnaNotification(title, options) {
      try {
        window.ANA.notify(String(title || "ANA"), String((options && options.body) || ""));
      } catch (e) {}
    }
    AnaNotification.permission = "default";
    AnaNotification.requestPermission = function () {
      try { window.ANA.requestPermission(); } catch (e) {}
      AnaNotification.permission = "granted";
      return Promise.resolve("granted");
    };
    window.Notification = AnaNotification;
    window.__anaBridgeInstalled = true;
  } catch (e) {}
})();
