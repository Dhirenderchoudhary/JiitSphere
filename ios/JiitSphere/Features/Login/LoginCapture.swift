import Foundation

/// Replaces the browser extension: watches the portal's own network answers for a successful login.
enum LoginCapture {
    static let handlerName = "jiitLogin"

    static let extractorSource = """
    function loginFrom(raw) {
      var body = raw;
      try { if (typeof raw === 'string') body = JSON.parse(raw); } catch (e) { return null; }
      if (!body || !body.status || body.status.responseStatus !== 'Success') return null;
      var res = body.response || {};
      var flat = res;
      if (res.regdata) {
        var inst = (res.regdata.institutelist || [])[0] || {};
        flat = Object.assign({}, res.regdata, { value: inst.value, label: inst.label });
      }
      return flat.token && flat.value ? flat : null;
    }
    """

    static let userScript = extractorSource + """

    (function () {
      function report(raw) {
        var login = loginFrom(raw);
        if (login) window.webkit.messageHandlers.\(handlerName).postMessage(JSON.stringify(login));
      }
      var send = XMLHttpRequest.prototype.send;
      XMLHttpRequest.prototype.send = function () {
        var self = this;
        this.addEventListener('load', function () {
          if (self.responseType === 'json') report(self.response);
          else if (self.responseType === '' || self.responseType === 'text') report(self.responseText);
        });
        return send.apply(this, arguments);
      };
      var nativeFetch = window.fetch;
      window.fetch = function () {
        return nativeFetch.apply(this, arguments).then(function (response) {
          if ((response.headers.get('content-type') || '').indexOf('json') !== -1) {
            response.clone().text().then(report, function () {});
          }
          return response;
        });
      };
    })();
    """

    static let portalURL = URL(string: "https://webportal.jiit.ac.in:6011/studentportal/")!
    static let allowedHosts = ["webportal.jiit.ac.in", "accounts.google.com", "accounts.youtube.com", "gstatic.com", "googleapis.com", "google.com"]

    static func isAllowed(host: String?) -> Bool {
        guard let host = host?.lowercased() else { return false }
        return allowedHosts.contains { host == $0 || host.hasSuffix("." + $0) }
    }

    static func parse(message: Any) -> [String: Any]? {
        guard let text = message as? String, let data = text.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              obj["token"] != nil, obj["value"] != nil else { return nil }
        return obj
    }
}
