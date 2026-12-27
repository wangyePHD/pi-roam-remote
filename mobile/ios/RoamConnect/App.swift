import UIKit

@main
final class AppDelegate: UIResponder, UIApplicationDelegate {
    func application(_ application: UIApplication,
                     configurationForConnecting session: UISceneSession,
                     options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let scene = UISceneConfiguration(name: nil, sessionRole: session.role)
        scene.delegateClass = SceneDelegate.self
        return scene
    }
}

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession,
               options connectionOptions: UIScene.ConnectionOptions) {
        guard let scene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: scene)
        window.tintColor = Theme.mint
        window.overrideUserInterfaceStyle = .dark
        window.rootViewController = UINavigationController(rootViewController: HomeController())
        window.makeKeyAndVisible()
        self.window = window
    }
}

enum Theme {
    static let navy = UIColor(red: 0.027, green: 0.058, blue: 0.125, alpha: 1)
    static let panel = UIColor(red: 0.071, green: 0.122, blue: 0.204, alpha: 1)
    static let mint = UIColor(red: 0.34, green: 0.933, blue: 0.809, alpha: 1)
    static let muted = UIColor(red: 0.67, green: 0.74, blue: 0.83, alpha: 1)

    static func label(_ text: String, _ style: UIFont.TextStyle, color: UIColor = .white) -> UILabel {
        let label = UILabel()
        label.text = text
        label.textColor = color
        label.font = .preferredFont(forTextStyle: style)
        label.adjustsFontForContentSizeCategory = true
        label.numberOfLines = 0
        return label
    }

    static func stack(_ views: [UIView], gap: CGFloat = 12,
                      axis: NSLayoutConstraint.Axis = .vertical) -> UIStackView {
        let stack = UIStackView(arrangedSubviews: views)
        stack.axis = axis
        stack.spacing = gap
        return stack
    }

    static func card(_ views: [UIView]) -> UIStackView {
        let box = stack(views, gap: 16)
        box.isLayoutMarginsRelativeArrangement = true
        box.directionalLayoutMargins = .init(top: 20, leading: 20, bottom: 20, trailing: 20)
        box.backgroundColor = panel
        box.layer.cornerRadius = 24
        box.layer.cornerCurve = .continuous
        return box
    }
}

extension UIViewController {
    func alert(_ title: String, _ message: String, actions: [UIAlertAction] = []) {
        let prompt = UIAlertController(title: title, message: message, preferredStyle: .alert)
        actions.forEach(prompt.addAction)
        prompt.addAction(UIAlertAction(title: actions.isEmpty ? "好" : "取消", style: .cancel))
        present(prompt, animated: true)
    }
}
