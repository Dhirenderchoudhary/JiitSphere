package com.jiitsphere.app.login

import com.jiitsphere.app.core.parseJson
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Replaces the browser extension: watches the portal's own network answers for a successful login. */
object LoginCapture {
    const val BRIDGE = "jiitNative"

    const val EXTRACTOR = """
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

    val userScript = EXTRACTOR + """
    (function () {
      if (window.__jiitHooked) return;
      window.__jiitHooked = true;
      function report(raw) {
        var login = loginFrom(raw);
        if (login) $BRIDGE.postLogin(JSON.stringify(login));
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

    const val PORTAL_URL = "https://webportal.jiit.ac.in:6011/studentportal/"
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    private val allowedHosts = listOf("webportal.jiit.ac.in", "accounts.google.com", "accounts.youtube.com", "gstatic.com", "googleapis.com", "google.com")

    fun isAllowed(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return allowedHosts.any { h == it || h.endsWith(".$it") }
    }

    /** Returns the login map only when it carries both a token and a value. */
    fun parse(message: String): Map<String, Any?>? {
        val obj = parseJson(message) as? JsonObject ?: return null
        if (obj["token"] == null || obj["value"] == null) return null
        return obj.mapValues { (_, v) -> if (v is JsonNull) null else if (v is JsonPrimitive) v.content else v.toString() }
    }
}
