/**
 * Compatibility Proxy 1.3.0 - generic HTTP/HTTPS reverse proxy
 * Open / for configuration. All other paths (except /_proxy/*) are proxied.
 */
"use strict";

const http = require("http");
const https = require("https");
const fs = require("fs");
const path = require("path");
const net = require("net");

const CONFIG_FILE = path.join(__dirname, "config.json");
const DEFAULT_CONFIG = {
  listenHost: "127.0.0.1",
  listenPort: 3000,
  targetProtocol: "https",
  targetHost: "192.168.1.1",
  ipVersion: "auto",
  targetPort: 443,
  tlsMode: "auto",
  tlsMinVersion: "TLSv1",
  tlsMaxVersion: "TLSv1.3",
  cipherProfile: "legacy",
  customCiphers: "ALL:@SECLEVEL=0",
  rejectUnauthorized: false,
  timeoutMs: 30000
};

function loadConfig() {
  try {
    return { ...DEFAULT_CONFIG, ...JSON.parse(fs.readFileSync(CONFIG_FILE, "utf8")) };
  } catch {
    fs.writeFileSync(CONFIG_FILE, JSON.stringify(DEFAULT_CONFIG, null, 2));
    return { ...DEFAULT_CONFIG };
  }
}

let config = loadConfig();
let currentAgent = null;

function versions() {
  return ["TLSv1", "TLSv1.1", "TLSv1.2", "TLSv1.3"];
}

function targetUrl() {
  const host = String(config.targetHost).includes(":") && !String(config.targetHost).startsWith("[")
    ? `[${config.targetHost}]`
    : config.targetHost;
  return new URL(`${config.targetProtocol}://${host}:${config.targetPort}`);
}

function rebuildAgent() {
  if (currentAgent) currentAgent.destroy();
  if (config.targetProtocol === "http") {
    currentAgent = new http.Agent({ keepAlive: true, maxSockets: 20 });
    return currentAgent;
  }

  const opts = {
    keepAlive: true,
    maxSockets: 20,
    rejectUnauthorized: !!config.rejectUnauthorized
  };

  if (config.tlsMode === "auto") {
    opts.minVersion = config.tlsMinVersion;
    opts.maxVersion = config.tlsMaxVersion;
  } else {
    opts.minVersion = config.tlsMode;
    opts.maxVersion = config.tlsMode;
  }

  if (config.cipherProfile === "legacy") opts.ciphers = "ALL:@SECLEVEL=0";
  if (config.cipherProfile === "modern") opts.ciphers = "HIGH:!aNULL:!eNULL";
  if (config.cipherProfile === "custom" && config.customCiphers.trim()) {
    opts.ciphers = config.customCiphers.trim();
  }

  currentAgent = new https.Agent(opts);
  return currentAgent;
}

function validate(input) {
  if (!["http", "https"].includes(input.targetProtocol)) throw Error("Chọn HTTP hoặc HTTPS.");
  const host = String(input.targetHost || "").trim();
  if (!host || !/^[a-zA-Z0-9.:[\]-]+$/.test(host)) throw Error("IP/hostname không hợp lệ.");
  const port = Number(input.targetPort);
  if (!Number.isInteger(port) || port < 1 || port > 65535) throw Error("Cổng phải từ 1 đến 65535.");
  if (!["auto", ...versions()].includes(input.tlsMode)) throw Error("Chế độ TLS không hợp lệ.");
  if (!versions().includes(input.tlsMinVersion) || !versions().includes(input.tlsMaxVersion)) {
    throw Error("Khoảng TLS không hợp lệ.");
  }
  if (versions().indexOf(input.tlsMinVersion) > versions().indexOf(input.tlsMaxVersion)) {
    throw Error("TLS thấp nhất không được cao hơn TLS cao nhất.");
  }
  if (!["legacy", "modern", "custom"].includes(input.cipherProfile)) throw Error("Cipher không hợp lệ.");

  return {
    ...config,
    targetProtocol: input.targetProtocol,
    targetHost: host.replace(/^\[|\]$/g, ""),
    targetPort: port,
    tlsMode: input.tlsMode,
    tlsMinVersion: input.tlsMinVersion,
    tlsMaxVersion: input.tlsMaxVersion,
    cipherProfile: input.cipherProfile,
    customCiphers: String(input.customCiphers || ""),
    rejectUnauthorized: input.rejectUnauthorized === true,
    timeoutMs: 30000
  };
}

const settingsHtml = fs.readFileSync(path.join(__dirname, "settings.html"));
function json(res, code, obj) {
  res.writeHead(code, {
    "content-type": "application/json; charset=utf-8",
    "cache-control": "no-store"
  });
  res.end(JSON.stringify(obj));
}

const HOP_BY_HOP = new Set([
  "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
  "te", "trailer", "transfer-encoding", "upgrade"
]);

function cleanHeaders(headers) {
  const out = { ...headers };
  const connectionTokens = String(headers.connection || "")
    .split(",").map(x => x.trim().toLowerCase()).filter(Boolean);
  for (const key of HOP_BY_HOP) delete out[key];
  for (const key of connectionTokens) delete out[key];
  return out;
}

function mapSetCookie(value) {
  if (!value) return value;
  const list = Array.isArray(value) ? value : [value];
  return list.map(cookie =>
    String(cookie)
      .replace(/;\s*Domain=[^;]*/ig, "")
      .replace(/;\s*Secure\b/ig, "")
  );
}

function localBase() {
  return `http://${config.listenHost}:${config.listenPort}`;
}

function mapLocation(value, target) {
  if (!value) return value;
  try {
    const u = new URL(value, target);
    if (u.origin === target.origin) {
      // Keep the modem's path at the local root. The proxy catches all non-config paths.
      return u.pathname + u.search + u.hash;
    }
  } catch {}
  return value;
}

function proxyRequest(req, res) {
  let dest;
  try {
    dest = targetUrl();
  } catch (err) {
    res.writeHead(500, { "content-type": "text/plain; charset=utf-8" });
    return res.end("Cấu hình địa chỉ modem không hợp lệ: " + err.message);
  }

  // /device/* is accepted for backward compatibility; all other non-reserved paths
  // are forwarded unchanged so root-relative modem assets and CGI endpoints work.
  let remotePath = req.url || "/";
  if (remotePath === "/device" || remotePath === "/_modem" || remotePath === "/_modem/") remotePath = "/";
  else if (remotePath.startsWith("/device/")) remotePath = remotePath.slice(7) || "/";
  else if (remotePath.startsWith("/_modem/")) remotePath = remotePath.slice(7) || "/";

  const transport = config.targetProtocol === "https" ? https : http;
  const headers = cleanHeaders(req.headers);
  headers.host = dest.host;
  headers["accept-encoding"] = "identity";

  // Translate browser-local origin/referer to the modem origin rather than dropping
  // them; some modem login pages use these headers for CSRF/origin checks.
  if (headers.origin) headers.origin = dest.origin;
  if (headers.referer) {
    try {
      const ref = new URL(headers.referer);
      if (ref.host === `${config.listenHost}:${config.listenPort}` || ref.host === config.listenHost) {
        headers.referer = `${dest.origin}${ref.pathname}${ref.search}${ref.hash}`;
      }
    } catch {}
  }

  const upstream = transport.request({
    hostname: config.targetHost,
    // family=4/6 forces DNS/address family; auto lets Node choose.
    family: config.ipVersion === "ipv4" ? 4 : (config.ipVersion === "ipv6" ? 6 : 0),
    port: config.targetPort,
    method: req.method,
    path: remotePath,
    headers,
    agent: currentAgent,
    timeout: config.timeoutMs
  }, remote => {
    const responseHeaders = cleanHeaders(remote.headers);
    if (responseHeaders.location) {
      responseHeaders.location = mapLocation(responseHeaders.location, dest);
    }
    if (responseHeaders["set-cookie"]) {
      responseHeaders["set-cookie"] = mapSetCookie(responseHeaders["set-cookie"]);
    }

    // The browser speaks HTTP to this local proxy, so remove transport-only HSTS.
    delete responseHeaders["strict-transport-security"];
    res.writeHead(remote.statusCode || 502, responseHeaders);
    remote.pipe(res);
  });

  upstream.on("timeout", () => upstream.destroy(new Error("Quá thời gian chờ modem phản hồi.")));
  upstream.on("error", err => {
    console.error("Upstream error:", err.message);
    if (!res.headersSent) {
      res.writeHead(502, { "content-type": "text/plain; charset=utf-8", "cache-control": "no-store" });
    }
    if (!res.writableEnded) res.end("Không kết nối được modem: " + err.message);
  });

  req.on("aborted", () => upstream.destroy());
  res.on("close", () => {
    if (!res.writableEnded) upstream.destroy();
  });
  req.pipe(upstream);
}

const server = http.createServer((req, res) => {
  const pathname = (() => {
    try { return new URL(req.url, "http://localhost").pathname; }
    catch { return req.url; }
  })();

  // Configuration page must always be the first page.
  if (pathname === "/" && req.method === "GET") {
    res.writeHead(200, {
      "content-type": "text/html; charset=utf-8",
      "cache-control": "no-store"
    });
    return res.end(settingsHtml);
  }

  if (pathname === "/_proxy/config" && req.method === "GET") {
    return json(res, 200, {
      ...config,
      nodeVersion: process.version,
      opensslVersion: process.versions.openssl
    });
  }

  if (pathname === "/_proxy/config" && req.method === "POST") {
    let body = "";
    req.setEncoding("utf8");
    req.on("data", chunk => {
      body += chunk;
      if (body.length > 20000) req.destroy();
    });
    req.on("end", () => {
      try {
        config = validate(JSON.parse(body));
        fs.writeFileSync(CONFIG_FILE, JSON.stringify(config, null, 2));
        rebuildAgent();
        json(res, 200, { ok: true, message: "Đã lưu cấu hình. Có thể kết nối modem." });
      } catch (err) {
        json(res, 400, { ok: false, message: err.message });
      }
    });
    return;
  }

  if (pathname === "/_proxy/status") {
    return json(res, 200, {
      running: true,
      target: `${config.targetProtocol}://${config.targetHost.includes(":") ? "[" + config.targetHost + "]" : config.targetHost}:${config.targetPort}`,
      ipVersion: config.ipVersion || "auto",
      tlsMode: config.targetProtocol === "https" ? config.tlsMode : "HTTP - không dùng TLS",
      nodeVersion: process.version,
      opensslVersion: process.versions.openssl
    });
  }

  // All other HTTP methods and paths are transparently forwarded to the modem.
  return proxyRequest(req, res);
});

rebuildAgent();

server.listen(config.listenPort, config.listenHost, () => {
  console.log("Compatibility Proxy 1.3.0 running");
  console.log(`CONFIG: http://${config.listenHost}:${config.listenPort}/`);
  console.log(`MODEM:  http://${config.listenHost}:${config.listenPort}/`);
  console.log(`Node ${process.version} | OpenSSL ${process.versions.openssl}`);
  console.log("Proxy chỉ lắng nghe trên loopback; không mở ra Internet.");
});

process.on("SIGINT", () => {
  if (currentAgent) currentAgent.destroy();
  server.close(() => process.exit(0));
});
