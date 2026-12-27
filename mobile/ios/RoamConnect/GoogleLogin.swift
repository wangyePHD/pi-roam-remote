import Foundation
import CryptoKit

struct GoogleRequest {
    let clientID: String
    let redirectScheme: String
    let state: String
    let verifier: String
    var redirectURI: String { redirectScheme + ":/oauth2redirect" }

    init?(clientID: String) {
        let suffix = ".apps.googleusercontent.com"
        let identifier = String(clientID.dropLast(suffix.count))
        guard clientID.hasSuffix(suffix), !identifier.isEmpty,
              identifier.allSatisfy({ $0.isASCII && ($0.isLetter || $0.isNumber || $0 == "-") }) else { return nil }
        self.clientID = clientID
        redirectScheme = "com.googleusercontent.apps." + identifier
        state = Self.randomString()
        verifier = Self.randomString()
    }

    private static func randomString() -> String {
        var rng = SystemRandomNumberGenerator()
        return base64URL(Data((0..<32).map { _ in UInt8.random(in: 0...255, using: &rng) }))
    }

    private static func base64URL(_ data: Data) -> String {
        data.base64EncodedString().replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
    }

    static func challenge(_ verifier: String) -> String {
        base64URL(Data(SHA256.hash(data: Data(verifier.utf8))))
    }

    var authorizationURL: URL {
        var url = URLComponents(string: "https://accounts.google.com/o/oauth2/v2/auth")!
        url.queryItems = [
            URLQueryItem(name: "client_id", value: clientID),
            URLQueryItem(name: "redirect_uri", value: redirectURI),
            URLQueryItem(name: "response_type", value: "code"),
            URLQueryItem(name: "scope", value: "openid email"),
            URLQueryItem(name: "state", value: state),
            URLQueryItem(name: "code_challenge", value: Self.challenge(verifier)),
            URLQueryItem(name: "code_challenge_method", value: "S256"),
            URLQueryItem(name: "prompt", value: "select_account")
        ]
        return url.url!
    }

    func code(from callback: URL) -> String? {
        guard let url = URLComponents(url: callback, resolvingAgainstBaseURL: false),
              url.scheme == redirectScheme, url.host == nil, url.path == "/oauth2redirect",
              let items = url.queryItems,
              !items.contains(where: { $0.name == "error" }),
              items.filter({ $0.name == "state" }).map(\.value) == [state],
              let code = items.first(where: { $0.name == "code" })?.value, !code.isEmpty else { return nil }
        return code
    }

    func tokenRequest(code: String) -> URLRequest {
        var form = URLComponents()
        form.queryItems = [
            URLQueryItem(name: "client_id", value: clientID),
            URLQueryItem(name: "code", value: code),
            URLQueryItem(name: "redirect_uri", value: redirectURI),
            URLQueryItem(name: "grant_type", value: "authorization_code"),
            URLQueryItem(name: "code_verifier", value: verifier)
        ]
        var request = URLRequest(url: URL(string: "https://oauth2.googleapis.com/token")!)
        request.httpMethod = "POST"
        request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        request.httpBody = form.percentEncodedQuery?.replacingOccurrences(of: "+", with: "%2B").data(using: .utf8)
        return request
    }

    static func account(from data: Data) throws -> GoogleAccount {
        struct Profile: Decodable { let sub: String; let email: String; let email_verified: Bool }
        let profile = try JSONDecoder().decode(Profile.self, from: data)
        guard profile.email_verified, !profile.sub.isEmpty, !profile.email.isEmpty else { throw URLError(.cannotParseResponse) }
        return GoogleAccount(subject: profile.sub, email: profile.email)
    }

    func signIn(code: String) async throws -> GoogleAccount {
        struct Response: Decodable { let access_token: String }
        let session = URLSession(configuration: .ephemeral)
        defer { session.invalidateAndCancel() }
        func load(_ request: URLRequest) async throws -> Data {
            let (data, response) = try await session.data(for: request)
            guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }
            return data
        }
        let result = try await load(tokenRequest(code: code))
        let token = try JSONDecoder().decode(Response.self, from: result)
        var request = URLRequest(url: URL(string: "https://openidconnect.googleapis.com/v1/userinfo")!)
        request.setValue("Bearer " + token.access_token, forHTTPHeaderField: "Authorization")
        return try Self.account(from: await load(request))
    }
}

#if os(iOS)
import AuthenticationServices

@MainActor
final class GoogleLogin: NSObject, ASWebAuthenticationPresentationContextProviding {
    private var session: ASWebAuthenticationSession?
    private let anchor: UIWindow
    static var clientID: String { Bundle.main.object(forInfoDictionaryKey: "GIDClientID") as? String ?? "" }

    init(anchor: UIWindow) { self.anchor = anchor }

    func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor { anchor }

    func start(_ request: GoogleRequest) async throws -> GoogleAccount? {
        defer { session = nil }
        let callback: URL? = try await withCheckedThrowingContinuation { continuation in
            let auth = ASWebAuthenticationSession(url: request.authorizationURL,
                                                  callbackURLScheme: request.redirectScheme) { url, error in
                if let error = error as? ASWebAuthenticationSessionError, error.code == .canceledLogin {
                    continuation.resume(returning: nil)
                } else if let error {
                    continuation.resume(throwing: error)
                } else {
                    continuation.resume(returning: url)
                }
            }
            auth.presentationContextProvider = self
            session = auth
            if !auth.start() { continuation.resume(throwing: URLError(.cannotConnectToHost)) }
        }
        guard let callback else { return nil }
        guard let code = request.code(from: callback) else { throw URLError(.badServerResponse) }
        return try await request.signIn(code: code)
    }
}
#endif
