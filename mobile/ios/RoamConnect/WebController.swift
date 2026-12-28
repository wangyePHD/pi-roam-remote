import UIKit
import WebKit

final class WebController: UIViewController, WKNavigationDelegate, WKUIDelegate {
    var onPaired: ((Connection) -> Void)?
    private let link: Connection
    private let web: WKWebView
    private let floating = UIButton(type: .system)
    private var rightEdge = true
    private var relativeHeight: CGFloat = 0.26
    private let progress = UIActivityIndicatorView(style: .medium)
    private var didCommitPage = false

    init(_ connection: Connection) {
        link = connection
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .default()
        web = WKWebView(frame: .zero, configuration: configuration)
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError() }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = Theme.navy
        web.navigationDelegate = self
        web.uiDelegate = self
        web.allowsBackForwardNavigationGestures = true
        web.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(web)
        let safe = view.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            web.topAnchor.constraint(equalTo: safe.topAnchor),
            web.leadingAnchor.constraint(equalTo: safe.leadingAnchor),
            web.trailingAnchor.constraint(equalTo: safe.trailingAnchor),
            web.bottomAnchor.constraint(equalTo: safe.bottomAnchor)
        ])
        floating.setImage(UIImage(systemName: "ellipsis"), for: .normal)
        floating.accessibilityLabel = "控制菜单"
        floating.accessibilityHint = "轻点返回设备列表或刷新，拖动可调整位置"
        floating.backgroundColor = Theme.navy.withAlphaComponent(0.86)
        floating.layer.cornerRadius = 22
        floating.layer.borderWidth = 1
        floating.layer.borderColor = Theme.mint.withAlphaComponent(0.36).cgColor
        floating.tintColor = Theme.mint
        floating.showsMenuAsPrimaryAction = true
        floating.menu = UIMenu(children: [
            UIAction(title: "返回设备列表", image: UIImage(systemName: "rectangle.grid.1x2")) { [weak self] _ in
                self?.navigationController?.popViewController(animated: true)
            },
            UIAction(title: "刷新", image: UIImage(systemName: "arrow.clockwise")) { [weak self] _ in
                self?.reloadPage()
            },
            UIAction(title: "从已保存的入口重连", image: UIImage(systemName: "link"),
                     attributes: link.entry == nil ? .disabled : []) { [weak self] _ in
                guard let self, let entry = self.link.entry else { return }
                self.web.load(URLRequest(url: entry))
            },
            UIAction(title: "网页后退", image: UIImage(systemName: "chevron.backward")) { [weak self] _ in
                self?.web.goBack()
            }
        ])
        floating.addGestureRecognizer(UIPanGestureRecognizer(target: self, action: #selector(moveMenu(_:))))
        progress.color = Theme.mint
        progress.isUserInteractionEnabled = false
        progress.center = CGPoint(x: 22, y: 22)
        floating.addSubview(progress)
        view.addSubview(floating)
        reloadPage()
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        let safe = view.safeAreaLayoutGuide.layoutFrame.insetBy(dx: 6, dy: 6)
        floating.frame = CGRect(x: rightEdge ? safe.maxX - 44 : safe.minX,
                                y: safe.minY + (safe.height - 44) * relativeHeight, width: 44, height: 44)
    }

    @objc private func moveMenu(_ gesture: UIPanGestureRecognizer) {
        let safe = view.safeAreaLayoutGuide.layoutFrame.insetBy(dx: 28, dy: 28)
        let point = gesture.location(in: view)
        let y = min(max(point.y, safe.minY), safe.maxY)
        floating.center = CGPoint(x: min(max(point.x, safe.minX), safe.maxX), y: y)
        if gesture.state == .ended || gesture.state == .cancelled {
            rightEdge = point.x >= safe.midX
            relativeHeight = (y - safe.minY) / max(1, safe.height)
            UIView.animate(withDuration: 0.2) { self.floating.center.x = self.rightEdge ? safe.maxX : safe.minX }
        }
    }

    private func setLoading(_ active: Bool) {
        floating.setImage(active ? nil : UIImage(systemName: "ellipsis"), for: .normal)
        if active { progress.startAnimating() } else { progress.stopAnimating() }
    }

    private func reloadPage() {
        if didCommitPage, web.reload() != nil { return }
        web.load(URLRequest(url: link.url))
    }

    func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        guard action.targetFrame?.isMainFrame != false else {
            decisionHandler(.allow)
            return
        }
        guard action.request.url?.scheme?.lowercased() == "https" else {
            decisionHandler(.cancel)
            return
        }
        if action.targetFrame == nil {
            decisionHandler(.cancel)
            webView.load(action.request)
        } else {
            decisionHandler(.allow)
        }
    }

    func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) {
        setLoading(true)
    }

    func webView(_ webView: WKWebView, didCommit navigation: WKNavigation!) {
        didCommitPage = true
    }

    func webView(_ webView: WKWebView, decidePolicyFor response: WKNavigationResponse,
                 decisionHandler: @escaping (WKNavigationResponsePolicy) -> Void) {
        if onPaired != nil, response.isForMainFrame,
           let http = response.response as? HTTPURLResponse, http.statusCode >= 400 {
            decisionHandler(.cancel)
            setLoading(false)
            alert("快速连接失败", "请确认电脑在线。为方便以后重连，请改扫「常用设备」入口，并在本机登录 Radius。", actions: [
                UIAlertAction(title: "设备列表", style: .default) { [weak self] _ in
                    self?.navigationController?.popViewController(animated: true)
                }
            ])
        } else {
            decisionHandler(.allow)
        }
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        setLoading(false)
        guard let paired = onPaired, let url = webView.url, let page = Connection(url.absoluteString),
              page.entry != nil, page.entry == link.entry,
              page.entry == url || url.path == "/" || url.path.hasPrefix("/at/") else { return }
        onPaired = nil
        paired(page)
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        failed(error)
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        failed(error)
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) { failed(nil) }

    private func failed(_ error: Error?) {
        setLoading(false)
        if let error = error as? URLError, error.code == .cancelled { return }
        guard presentedViewController == nil, view.window != nil else { return }
        alert("无法打开 Pi", "请检查网络与服务器地址，或返回设备列表从常用入口重新连接。", actions: [
            UIAlertAction(title: "重试", style: .default) { [weak self] _ in self?.reloadPage() }
        ])
    }

    func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping () -> Void) {
        let prompt = UIAlertController(title: frame.securityOrigin.host, message: message, preferredStyle: .alert)
        prompt.addAction(UIAlertAction(title: "好", style: .default) { _ in completionHandler() })
        present(prompt, animated: true)
    }

    func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
        let prompt = UIAlertController(title: frame.securityOrigin.host, message: message, preferredStyle: .alert)
        prompt.addAction(UIAlertAction(title: "取消", style: .cancel) { _ in completionHandler(false) })
        prompt.addAction(UIAlertAction(title: "确定", style: .default) { _ in completionHandler(true) })
        present(prompt, animated: true)
    }

    func webView(_ webView: WKWebView, runJavaScriptTextInputPanelWithPrompt message: String,
                 defaultText: String?, initiatedByFrame frame: WKFrameInfo,
                 completionHandler: @escaping (String?) -> Void) {
        let prompt = UIAlertController(title: frame.securityOrigin.host, message: message, preferredStyle: .alert)
        prompt.addTextField { $0.text = defaultText }
        prompt.addAction(UIAlertAction(title: "取消", style: .cancel) { _ in completionHandler(nil) })
        prompt.addAction(UIAlertAction(title: "确定", style: .default) { [weak prompt] _ in
            completionHandler(prompt?.textFields?.first?.text)
        })
        present(prompt, animated: true)
    }
}
