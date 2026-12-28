import UIKit
import WebKit

final class HomeController: UIViewController {
    private let store = DeviceStore()
    private let content = Theme.stack([], gap: 24)
    private let busy = UIActivityIndicatorView(style: .large)

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = Theme.navy
        let scroll = UIScrollView()
        scroll.alwaysBounceVertical = true
        view.addSubview(scroll)
        scroll.addSubview(content)
        view.addSubview(busy)
        for item in [scroll, content, busy] { item.translatesAutoresizingMaskIntoConstraints = false }
        let safe = view.safeAreaLayoutGuide, frame = scroll.frameLayoutGuide, area = scroll.contentLayoutGuide
        let width = content.widthAnchor.constraint(equalTo: frame.widthAnchor, constant: -40)
        width.priority = .defaultHigh
        NSLayoutConstraint.activate([
            scroll.topAnchor.constraint(equalTo: safe.topAnchor),
            scroll.leadingAnchor.constraint(equalTo: safe.leadingAnchor),
            scroll.trailingAnchor.constraint(equalTo: safe.trailingAnchor),
            scroll.bottomAnchor.constraint(equalTo: safe.bottomAnchor),
            content.widthAnchor.constraint(lessThanOrEqualToConstant: 570), width,
            area.widthAnchor.constraint(equalTo: frame.widthAnchor),
            content.centerXAnchor.constraint(equalTo: area.centerXAnchor),
            content.topAnchor.constraint(equalTo: area.topAnchor, constant: 24),
            content.bottomAnchor.constraint(equalTo: area.bottomAnchor, constant: -30),
            busy.centerXAnchor.constraint(equalTo: safe.centerXAnchor),
            busy.centerYAnchor.constraint(equalTo: safe.centerYAnchor)
        ])
        if store.account != nil, GoogleRequest(clientID: GoogleLogin.clientID) == nil {
            Task { await switchTo(nil) }
        } else {
            render()
        }
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        navigationController?.setNavigationBarHidden(true, animated: animated)
    }

    private func render() {
        content.arrangedSubviews.forEach { $0.removeFromSuperview() }
        let devices = store.devices
        let mark = UIImageView(image: UIImage(named: "Mark"))
        mark.layer.cornerRadius = 13
        mark.layer.cornerCurve = .continuous
        mark.clipsToBounds = true
        mark.widthAnchor.constraint(equalToConstant: 50).isActive = true
        mark.heightAnchor.constraint(equalTo: mark.widthAnchor).isActive = true
        let title = Theme.label("Pi remote", .title2)
        title.font = UIFontMetrics(forTextStyle: .title2).scaledFont(for: .systemFont(ofSize: 24, weight: .bold))
        let profile = Theme.label(store.account?.email ?? "本机模式", .footnote, color: Theme.muted)
        profile.lineBreakMode = .byTruncatingMiddle
        profile.numberOfLines = 1
        let account = UIButton(type: .system)
        account.setPreferredSymbolConfiguration(.init(pointSize: 26), forImageIn: .normal)
        account.setImage(UIImage(systemName: "person.crop.circle"), for: .normal)
        account.accessibilityLabel = "账号与登录"
        account.widthAnchor.constraint(equalToConstant: 44).isActive = true
        account.heightAnchor.constraint(equalToConstant: 44).isActive = true
        account.addAction(UIAction { [weak self] _ in self?.accountOptions() }, for: .touchUpInside)
        let banner = Theme.stack([mark, Theme.stack([title, profile], gap: 3), account], axis: .horizontal)
        banner.alignment = .center
        content.addArrangedSubview(banner)

        let section = Theme.label("我的设备", .title2)
        section.font = UIFontMetrics(forTextStyle: .title2).scaledFont(for: .systemFont(ofSize: 22, weight: .bold))
        let count = Theme.label("\(devices.count) 台", .subheadline, color: Theme.muted)
        count.setContentHuggingPriority(.required, for: .horizontal)
        let heading = Theme.stack([section, count], axis: .horizontal)
        heading.alignment = .center
        content.addArrangedSubview(heading)
        content.setCustomSpacing(14, after: heading)
        if devices.isEmpty {
            let symbol = UIImageView(image: UIImage(systemName: "desktopcomputer.badge.plus"))
            symbol.preferredSymbolConfiguration = .init(pointSize: 43, weight: .light)
            symbol.contentMode = .center
            symbol.tintColor = Theme.mint
            symbol.heightAnchor.constraint(equalToConstant: 70).isActive = true
            let start = Theme.label("添加第一台设备", .title3)
            let note = Theme.label("扫描电脑上的 Pi 设备码，或使用对方发来的协作邀请。", .subheadline, color: Theme.muted)
            start.textAlignment = .center
            note.textAlignment = .center
            content.addArrangedSubview(Theme.card([symbol, start, note, addButtons()]))
        } else {
            content.addArrangedSubview(Theme.stack(devices.map(deviceCard)))
            content.addArrangedSubview(addButtons())
        }
        let note = Theme.label("设备保存在这台手机或平板上。每台 Pi 的登录与访问权限由 Pi 和 Radius 管理。", .footnote, color: Theme.muted)
        content.addArrangedSubview(note)
        if store.account == nil, GoogleRequest(clientID: GoogleLogin.clientID) != nil {
            let login = UIButton(type: .system)
            login.setTitle("使用 Google 账号登录", for: .normal)
            login.addAction(UIAction { [weak self] _ in self?.accountOptions() }, for: .touchUpInside)
            content.addArrangedSubview(login)
        }
    }

    private func addButtons() -> UIView {
        func button(_ title: String, _ symbol: String, primary: Bool, action: @escaping () -> Void) -> UIButton {
            var config = UIButton.Configuration.filled()
            config.baseBackgroundColor = primary ? Theme.mint : UIColor.white.withAlphaComponent(0.09)
            config.baseForegroundColor = primary ? Theme.navy : .white
            config.cornerStyle = .large
            config.image = UIImage(systemName: symbol)
            config.imagePadding = 7
            config.title = title
            let button = UIButton(configuration: config, primaryAction: UIAction { _ in action() })
            button.heightAnchor.constraint(greaterThanOrEqualToConstant: 52).isActive = true
            return button
        }
        let scan = button("扫码添加", "qrcode.viewfinder", primary: true) { [weak self] in self?.scan() }
        let type = button("填写链接", "link", primary: false) { [weak self] in self?.typeURL() }
        let row = Theme.stack([scan, type], gap: 10, axis: .horizontal)
        row.distribution = .fillEqually
        if traitCollection.preferredContentSizeCategory.isAccessibilityCategory || view.bounds.width < 360 {
            row.axis = .vertical
        }
        return row
    }

    private func deviceCard(_ device: Device) -> UIView {
        guard let link = Connection(device.address) else { return UIView() }
        let more = UIButton(type: .system)
        more.accessibilityLabel = "管理 \(device.name)"
        more.setImage(UIImage(systemName: "ellipsis"), for: .normal)
        more.widthAnchor.constraint(equalToConstant: 44).isActive = true
        more.heightAnchor.constraint(greaterThanOrEqualToConstant: 44).isActive = true
        more.showsMenuAsPrimaryAction = true
        more.menu = UIMenu(children: [
            UIAction(title: "修改名称", image: UIImage(systemName: "pencil")) { [weak self] _ in
                self?.rename(device)
            },
            UIAction(title: "移除设备", image: UIImage(systemName: "trash"), attributes: .destructive) { [weak self] _ in
                self?.alert("移除“\(device.name)”？", "只删除当前列表里的设备，不会退出 Pi 或更改访问权限。", actions: [
                    UIAlertAction(title: "移除", style: .destructive) { [weak self] _ in
                        self?.store.remove(device)
                        self?.render()
                    }
                ])
            }
        ])
        let name = Theme.label(device.name, .headline)
        let detail = Theme.label((link.usesRadius ? "Radius  ·  " : "HTTPS  ·  ") + link.destination, .caption1, color: Theme.muted)
        detail.lineBreakMode = .byTruncatingMiddle
        detail.numberOfLines = 1
        let icon = UIImageView(image: UIImage(systemName: "desktopcomputer"))
        icon.preferredSymbolConfiguration = .init(pointSize: 26)
        icon.tintColor = Theme.mint
        icon.contentMode = .center
        icon.widthAnchor.constraint(equalToConstant: 36).isActive = true
        let top = Theme.stack([icon, Theme.stack([name, detail], gap: 6), more], axis: .horizontal)
        top.alignment = .center
        var config = UIButton.Configuration.tinted()
        config.baseForegroundColor = Theme.mint
        config.title = "进入控制台"
        config.image = UIImage(systemName: "arrow.right")
        config.imagePlacement = .trailing
        config.imagePadding = 8
        config.cornerStyle = .large
        let go = UIButton(configuration: config, primaryAction: UIAction { [weak self] _ in self?.open(link) })
        go.accessibilityLabel = "进入 \(device.name)"
        go.heightAnchor.constraint(greaterThanOrEqualToConstant: 44).isActive = true
        return Theme.card([top, go])
    }

    private func rename(_ device: Device) {
        let box = UIAlertController(title: "修改设备名称", message: nil, preferredStyle: .alert)
        box.addTextField { $0.text = device.name }
        box.addAction(UIAlertAction(title: "取消", style: .cancel))
        box.addAction(UIAlertAction(title: "保存", style: .default) { [weak self, weak box] _ in
            self?.store.rename(device, to: box?.textFields?.first?.text ?? "")
            self?.render()
        })
        present(box, animated: true)
    }

    private func scan() {
        let scanner = ScannerController()
        scanner.modalPresentationStyle = .fullScreen
        scanner.onCode = { [weak self] raw in
            guard let self else { return }
            guard let quick = Connection.quick(raw) else { self.confirm(raw); return }
            let controller = WebController(quick.link)
            controller.onPaired = { [weak self] page in
                guard let self else { return }
                let saved = self.store.devices.first { $0.address == page.entry?.absoluteString }
                self.store.save(page, name: saved?.name ?? quick.name)
                self.render()
            }
            self.navigationController?.pushViewController(controller, animated: true)
        }
        present(scanner, animated: true)
    }

    private func typeURL() {
        let box = UIAlertController(title: "填写链接", message: "输入或粘贴完整的 HTTPS 设备链接或邀请。", preferredStyle: .alert)
        box.addTextField { field in
            field.placeholder = "https://"
            field.autocapitalizationType = .none
            field.autocorrectionType = .no
            field.keyboardType = .URL
            let config = UIPasteControl.Configuration()
            config.displayMode = .iconOnly
            config.baseForegroundColor = Theme.mint
            config.baseBackgroundColor = .clear
            let paste = UIPasteControl(configuration: config)
            paste.target = field
            paste.sizeToFit()
            field.rightView = paste
            field.rightViewMode = .always
        }
        box.addAction(UIAlertAction(title: "取消", style: .cancel))
        box.addAction(UIAlertAction(title: "下一步", style: .default) { [weak self, weak box] _ in
            self?.confirm(box?.textFields?.first?.text ?? "")
        })
        present(box, animated: true)
    }

    private func confirm(_ raw: String) {
        guard let link = Connection(raw) else {
            alert("无法识别链接", "请使用完整的 HTTPS 地址，或重新扫描 Pi 二维码。", actions: [
                UIAlertAction(title: "重新填写", style: .default) { [weak self] _ in self?.typeURL() },
                UIAlertAction(title: "重新扫码", style: .default) { [weak self] _ in self?.scan() }
            ])
            return
        }
        let title: String
        switch link.kind {
        case .signIn: title = "登录自己的设备"
        case .invitation: title = "打开协作邀请"
        case .direct: title = "添加设备"
        }
        let hint = link.entry == nil ? "此链接仅打开一次。加入后，请从 Radius 列表获取设备地址。" : "请确认地址，并为设备取个名字。"
        let note = link.usesRadius && link.kind == .direct && link.entry != nil
            ? "常用设备入口。首次请登录与 Mac 相同的 Radius 账号。之后从设备列表进入，登录失效时请在本机重新验证。" : hint
        let box = UIAlertController(title: title, message: "\(link.destination)\n\n\(note)", preferredStyle: .alert)
        if link.entry != nil {
            box.addTextField { field in
                field.placeholder = "设备名称"
                field.text = self.store.suggestedName(for: link)
                field.clearButtonMode = .always
            }
        }
        box.addAction(UIAlertAction(title: "取消", style: .cancel))
        box.addAction(UIAlertAction(title: link.entry == nil ? "仅打开" : "保存并进入", style: .default) { [weak self, weak box] _ in
            self?.store.save(link, name: box?.textFields?.first?.text ?? "")
            self?.render()
            self?.open(link)
        })
        present(box, animated: true)
    }

    private func open(_ link: Connection) {
        navigationController?.pushViewController(WebController(link), animated: true)
    }

    private func accountOptions() {
        var actions: [UIAlertAction] = []
        let note: String
        if let request = GoogleRequest(clientID: GoogleLogin.clientID) {
            note = "每个账号的设备列表独立保存在本机。切换账号或模式时会清除控制台网页数据，设备保留。Google 登录不代替 Pi 或 Radius 授权。"
            actions.append(UIAlertAction(title: store.account == nil ? "使用 Google 登录" : "切换 Google 账号", style: .default) { [weak self] _ in
                self?.signIn(request)
            })
        } else {
            note = "当前版本未配置 Google 登录。你可以直接添加设备，列表仅保存在本机。登录 Pi 或 Radius 请在控制台内完成。"
        }
        if store.account != nil {
            actions.append(UIAlertAction(title: "退出并返回本机模式", style: .destructive) { [weak self] _ in
                Task { await self?.switchTo(nil) }
            })
        } else {
            actions.append(UIAlertAction(title: "清除网页登录状态", style: .destructive) { [weak self] _ in
                self?.alert("清除所有控制台网页数据？", "下次打开 Pi 或 Radius 可能需要重新登录。已添加的设备不会删除。", actions: [
                    UIAlertAction(title: "清除", style: .destructive) { [weak self] _ in
                        Task { await self?.switchTo(nil) }
                    }
                ])
            })
        }
        alert(store.account?.email ?? "本机模式", note, actions: actions)
    }

    private func setBusy(_ value: Bool) {
        content.isUserInteractionEnabled = !value
        content.alpha = value ? 0.3 : 1
        if value { busy.startAnimating() } else { busy.stopAnimating() }
    }

    private func signIn(_ request: GoogleRequest) {
        guard let anchor = view.window else { return }
        setBusy(true)
        Task {
            defer { setBusy(false) }
            do {
                let login = GoogleLogin(anchor: anchor)
                if let profile = try await login.start(request) { await switchTo(profile) }
            } catch {
                alert("Google 登录未完成", "请检查网络与 iOS 客户端配置后重试。原设备列表不变。")
            }
        }
    }

    private func switchTo(_ profile: GoogleAccount?) async {
        setBusy(true)
        if profile == nil || profile?.subject != store.account?.subject {
            await WKWebsiteDataStore.default().removeData(ofTypes: WKWebsiteDataStore.allWebsiteDataTypes(), modifiedSince: .distantPast)
        }
        store.select(profile)
        render()
        setBusy(false)
    }
}
