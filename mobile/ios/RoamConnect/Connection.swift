import Foundation

struct ScanSequence {
    private var id = ""
    private var count = 0
    private var parts = [Int: String]()

    var progress: String { "已识别 \(parts.count) / \(count)，保持不动" }

    mutating func accept(_ raw: String) -> String? {
        guard raw.hasPrefix("pi-remote:part:") else { return raw }
        let fields = raw.split(separator: ":", maxSplits: 5, omittingEmptySubsequences: false)
        guard fields.count == 6, !fields[2].isEmpty, let index = Int(fields[3]), let total = Int(fields[4]),
              (2...64).contains(total), (0..<total).contains(index) else { return nil }
        if id != fields[2] || count != total {
            parts.removeAll()
            id = String(fields[2])
            count = total
        }
        parts[index] = String(fields[5])
        guard parts.count == total else { return nil }
        let code = (0..<total).compactMap { parts[$0] }.joined()
        return Connection.quick(code) == nil ? nil : code
    }
}

struct Connection {
    enum Kind { case signIn, invitation, direct }

    let url: URL
    let kind: Kind
    let usesRadius: Bool
    let entry: URL?

    static func quick(_ raw: String) -> (link: Connection, name: String)? {
        let prefix = "pi-remote:open:"
        guard raw.hasPrefix(prefix) else { return nil }
        let parts = raw.dropFirst(prefix.count).split(separator: "\n", maxSplits: 1, omittingEmptySubsequences: false)
        guard parts.count == 2, let decoded = String(parts[0]).removingPercentEncoding,
              let link = Connection(String(parts[1])) else { return nil }
        let name = decoded.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !name.isEmpty, !name.contains("\n"), !name.contains("\r") else { return nil }
        return (link, name)
    }

    init?(_ text: String) {
        let raw = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard raw.rangeOfCharacter(from: .whitespacesAndNewlines) == nil,
              !raw.contains("\\"),
              var parts = URLComponents(string: raw),
              parts.scheme?.lowercased() == "https",
              let host = parts.host, !host.isEmpty,
              parts.user == nil, parts.password == nil,
              (1...65535).contains(parts.port ?? 443),
              let original = parts.url else { return nil }

        usesRadius = host.lowercased() == "radius.earendil.com"
        let path = parts.path
        let signIn = path.contains("/_pi-roam/sign-in/link/")
        let marker = "roam-entry="
        let fragment = parts.percentEncodedFragment ?? ""
        let hasHint = usesRadius && !signIn && fragment.hasPrefix(marker)
        if hasHint {
            parts.fragment = nil
            guard let invitation = parts.url else { return nil }
            url = invitation
            kind = .invitation
        } else {
            url = original
            if signIn {
                kind = .signIn
            } else if path.contains("/_pi-roam/invite/") || path.contains("/_p4/invite/") {
                kind = .invitation
            } else {
                kind = .direct
            }
        }

        parts.scheme = "https"
        parts.host = host.lowercased()
        parts.query = nil
        parts.fragment = nil
        if usesRadius {
            // A relay's handle is not a server ID. Only substitute a same-origin path.
            let candidate = hasHint ? String(fragment.dropFirst(marker.count)) : parts.percentEncodedPath
            guard let base = Self.radiusPath(candidate, exact: hasHint) else {
                entry = nil
                return
            }
            parts.percentEncodedPath = base
        } else {
            parts.path = "/"
        }
        entry = parts.url
    }

    private static func radiusPath(_ path: String, exact: Bool) -> String? {
        let fields = path.components(separatedBy: "/")
        guard fields.count >= 4, !exact || fields.count == 4,
              fields[0].isEmpty, fields[1] == "pi",
              let org = fields[2].removingPercentEncoding,
              !["link", "join", "invite"].contains(org.lowercased()) else { return nil }
        for field in fields[2...3] {
            guard let name = field.removingPercentEncoding,
                  !["", ".", "..", "_pi-roam", "_p4"].contains(name),
                  !field.contains("&"),
                  name.rangeOfCharacter(from: CharacterSet(charactersIn: "/\\?#").union(.controlCharacters)) == nil
            else { return nil }
        }
        return fields.prefix(4).joined(separator: "/")
    }

    var destination: String {
        guard let entry else { return url.host ?? "" }
        return String(entry.absoluteString.dropFirst("https://".count).dropLast(usesRadius ? 0 : 1))
    }
}
