import Foundation

let suite = "RoamConnectTests.\(UUID().uuidString)"
let defaults = UserDefaults(suiteName: suite)!
defer { defaults.removePersistentDomain(forName: suite) }
let origin = "https://pi.example:9443/"
let radius = "https://radius.earendil.com/pi/team/server"
defaults.set([radius, origin, origin + "_p4/invite/never-store#key", radius], forKey: "RoamConnect.entries")
let store = DeviceStore(defaults: defaults)
precondition(store.account == nil && store.devices.map(\.address) == [radius, origin])
precondition(defaults.object(forKey: "RoamConnect.entries") == nil)
precondition(store.devices.first?.name == "server")
let prefix = "pi-remote:open:Mac%20%E4%B9%A6%E6%88%BF\n"
let grant = "https://studio.example.test/open?code=fixture%2B1#route=test"
var sequence = ScanSequence()
precondition(sequence.accept("pi-remote:part:old:0:2:invalid") == nil)
precondition(sequence.accept("pi-remote:part:fixture:1:2:" + grant) == nil)
precondition(sequence.accept("pi-remote:part:fixture:1:2:" + grant) == nil)
precondition(sequence.accept("pi-remote:part:fixture:0:2:" + prefix) == prefix + grant)
precondition(sequence.accept(grant) == grant)
let quick = Connection.quick(prefix + grant)!
precondition(quick.name == "Mac 书房" && quick.link.url.absoluteString == grant)
precondition(quick.link.entry?.absoluteString == "https://studio.example.test/")
for invalid in [grant, prefix, prefix + "file:///test", prefix + "http://test.example/", prefix + "https://user@example.test/", "pi-remote:open:%ZZ\n" + grant] {
    precondition(Connection.quick(invalid) == nil)
}
print("Quick-pair grant, display name and origin-only persistence passed")
let cases: [(String, Connection.Kind, String?)] = [
    (origin + "_pi-roam/sign-in/link/fake?x=A%2Fb&x=two#key%2Btest", .signIn, origin),
    (origin + "_pi-roam/invite/fake#abc", .invitation, origin),
    (origin + "_p4/invite/fake?scope=x#fake", .invitation, origin),
    (origin + "session?o=1#test", .direct, origin),
    (radius + "/_pi-roam/invite/fake?x=3#abc", .invitation, radius),
    (radius + "/_p4/invite/fake#abc", .invitation, radius),
    (radius + "/_pi-roam/sign-in/link/test?b=1#abc", .signIn, radius),
    (radius + "?a=2#fake", .direct, radius),
    ("https://radius.earendil.com/pi/link/opaque/not-a-real-token?x=3#abc", .direct, nil),
    ("https://radius.earendil.com/pi/join/opaque", .direct, nil),
    ("https://radius.earendil.com/pi/invite/opaque#fake", .direct, nil),
    ("https://radius.earendil.com/pi/%6Cink/opaque/fake", .direct, nil),
    ("https://radius.earendil.com/_p4/invite/test#abc", .invitation, nil),
    ("https://radius.earendil.com/pi/team/_pi-roam/invite/test#abc", .invitation, nil)
]
for (raw, kind, expected) in cases {
    let connection = Connection(" \(raw)\n")!
    precondition(connection.url.absoluteString == raw)
    precondition(connection.kind == kind && connection.entry?.absoluteString == expected)
    precondition(connection.usesRadius == raw.hasPrefix("https://radius.earendil.com/"))
    store.save(connection)
}
precondition(store.devices.map(\.address) == [radius, origin])
store.remove(store.devices[0])
precondition(store.devices.map(\.address) == [origin])
for invalid in ["http://pi.example", "javascript:void(0)", "", "https:///", "https://a@b.example", "https://pi.example:65536", "https://pi.example a"] {
    precondition(Connection(invalid) == nil)
}
let relay = "https://radius.earendil.com/pi/link/abc/secret?ref=one%2Ftwo&lang=zh"
let hint = "#roam-entry="
for base in ["/pi/org/server", "/pi/org%20name/%E6%B5%8B%E8%AF%95%2Bv2"] {
    let invitation = Connection(relay + hint + base)!
    precondition(invitation.kind == .invitation && invitation.url.absoluteString == relay)
    let address = "https://radius.earendil.com" + base
    precondition(invitation.entry?.absoluteString == address)
    store.save(invitation)
    precondition(store.devices.map(\.address) == [address, origin])
    precondition(store.devices.first?.address == address)
    store.remove(store.devices[0])
}
for invalid in ["https://other.example/pi/org/server", "//other.example/pi/o/s", "/pi/team", "/pi//s",
                "/pi/link/abc", "/pi/invite/abc", "/pi/join/abc", "/pi/team/server/secret", "/pi/../s",
                "/pi/org/%2E%2E", "/pi/org/a%2Fb", "/pi/org/server?token=test", "/pi/org/server&x=1"] {
    let connection = Connection(relay + hint + invalid)!
    precondition(connection.entry == nil && connection.url.absoluteString == relay)
    store.save(connection)
}
precondition(store.devices.map(\.address) == [origin])
for raw in [origin + "_p4/invite/test" + hint + "/pi/org/server",
            radius + "/_pi-roam/sign-in/link/test" + hint + "/pi/other/server",
            relay + "#existing%2Bfragment"] {
    precondition(Connection(raw)?.url.absoluteString == raw)
}
print("URL routing, relay hints and migration passed")

let me = GoogleAccount(subject: "test-owner", email: "owner@example.invalid")
let partner = GoogleAccount(subject: "test-guest", email: "guest@example.invalid")
store.select(me)
precondition(store.devices.isEmpty)
let remote = Connection(relay + hint + "/pi/team/server")!
store.save(remote, name: "工作室")
store.save(Connection(radius + "/_p4/invite/fake#abc")!)
precondition(store.devices == [Device(address: radius, name: "工作室")])
store.rename(store.devices[0], to: "  办公室  ")
store.save(Connection(origin + "_pi-roam/sign-in/link/fake?x=3#abc")!, name: "家里的 Mac")
let restored = DeviceStore(defaults: defaults)
precondition(restored.account == me && restored.devices.map(\.name) == ["家里的 Mac", "办公室"])
let persisted = defaults.persistentDomain(forName: suite)!.description
for transient in ["_p4/invite", "_pi-roam/sign-in", "abc/secret", "roam-entry=", "?x=", "#abc"] {
    precondition(!persisted.contains(transient))
}
store.select(partner)
precondition(store.devices.isEmpty)
store.save(remote, name: "小组项目")
store.select(nil)
precondition(store.devices.map(\.address) == [origin])
store.select(GoogleAccount(subject: me.subject, email: "updated@example.invalid"))
precondition(store.devices.map(\.name) == ["家里的 Mac", "办公室"])
store.remove(store.devices[1])
store.select(partner)
precondition(store.devices == [Device(address: radius, name: "小组项目")])
store.select(me)
precondition(store.devices.map(\.name) == ["家里的 Mac"])
print("Account selection, restoration, isolation and device operations passed")

precondition(GoogleRequest(clientID: "") == nil)
let request = GoogleRequest(clientID: "123-sample.apps.googleusercontent.com")!
precondition(request.redirectURI == "com.googleusercontent.apps.123-sample:/oauth2redirect")
precondition(request.verifier.count == 43 && request.verifier != request.state)
precondition(GoogleRequest.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk") == "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM")
let auth = URLComponents(url: request.authorizationURL, resolvingAgainstBaseURL: false)!
precondition(auth.host == "accounts.google.com")
precondition(auth.queryItems?.first(where: { $0.name == "code_challenge" })?.value == GoogleRequest.challenge(request.verifier))
precondition(!request.authorizationURL.absoluteString.contains(request.verifier))
let result = "?state=" + request.state + "&code=a%2Bb"
precondition(request.code(from: URL(string: request.redirectURI + result)!) == "a+b")
for invalid in ["other:/oauth2redirect" + result, request.redirectURI + "?state=wrong&code=test",
                request.redirectURI + result + "&error=access_denied", request.redirectURI + result + "&state=extra"] {
    precondition(request.code(from: URL(string: invalid)!) == nil)
}
let tokenRequest = request.tokenRequest(code: "a+b")
let form = String(decoding: tokenRequest.httpBody!, as: UTF8.self)
precondition(form.contains("code=a%2Bb") && !form.contains("client_secret") && form.contains(request.verifier))
let profile = Data(#"{"sub":"test-owner","email":"owner@example.invalid","email_verified":true,"picture":"unused"}"#.utf8)
let unverified = Data(#"{"sub":"test-owner","email":"owner@example.invalid","email_verified":false}"#.utf8)
precondition((try? GoogleRequest.account(from: profile)) == me)
precondition((try? GoogleRequest.account(from: unverified)) == nil)
print("Offline OAuth requests, callback, PKCE and userinfo tests passed")
