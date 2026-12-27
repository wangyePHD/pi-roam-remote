import Foundation

struct GoogleAccount: Equatable {
    let subject: String
    let email: String
}

struct Device: Equatable {
    let address: String
    let name: String
}

final class DeviceStore {
    private let defaults: UserDefaults
    private let accountKey = "PiRemote.account"
    private let legacyKey = "RoamConnect.entries"
    private let localKey = "PiRemote.devices.local"

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        if let legacy = defaults.stringArray(forKey: legacyKey) {
            var rows = defaults.array(forKey: localKey) as? [[String: String]] ?? []
            for address in legacy {
                guard let link = Connection(address), link.entry?.absoluteString == address,
                      !rows.contains(where: { $0["address"] == address }) else { continue }
                rows.append(["address": address, "name": Self.defaultName(link)])
            }
            defaults.set(rows, forKey: localKey)
            defaults.removeObject(forKey: legacyKey)
        }
    }

    var account: GoogleAccount? {
        guard let fields = defaults.dictionary(forKey: accountKey),
              let subject = fields["sub"] as? String, let email = fields["email"] as? String else { return nil }
        return GoogleAccount(subject: subject, email: email)
    }

    // Invoke after WebKit has cleared data from the previous identity.
    func select(_ account: GoogleAccount?) {
        if let account {
            defaults.set(["sub": account.subject, "email": account.email], forKey: accountKey)
        } else {
            defaults.removeObject(forKey: accountKey)
        }
    }

    private var deviceKey: String {
        account.map { "PiRemote.devices.google." + $0.subject } ?? localKey
    }

    private(set) var devices: [Device] {
        get {
            let rows = defaults.array(forKey: deviceKey) as? [[String: String]] ?? []
            return rows.compactMap { row in
                guard let address = row["address"], let name = row["name"],
                      Connection(address)?.entry?.absoluteString == address else { return nil }
                return Device(address: address, name: name)
            }
        }
        set { defaults.set(newValue.map { ["address": $0.address, "name": $0.name] }, forKey: deviceKey) }
    }

    private static func defaultName(_ link: Connection) -> String {
        if link.usesRadius, let entry = link.entry { return entry.lastPathComponent }
        return link.url.host ?? "我的 Pi"
    }

    func suggestedName(for link: Connection) -> String {
        devices.first { $0.address == link.entry?.absoluteString }?.name ?? Self.defaultName(link)
    }

    func save(_ link: Connection, name: String = "") {
        guard let address = link.entry?.absoluteString else { return }
        let title = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let device = Device(address: address, name: title.isEmpty ? suggestedName(for: link) : title)
        devices = [device] + devices.filter { $0.address != address }
    }

    func rename(_ device: Device, to name: String) {
        let title = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !title.isEmpty, let index = devices.firstIndex(of: device) else { return }
        devices[index] = Device(address: device.address, name: title)
    }

    func remove(_ device: Device) {
        devices.removeAll { $0.address == device.address }
    }
}
