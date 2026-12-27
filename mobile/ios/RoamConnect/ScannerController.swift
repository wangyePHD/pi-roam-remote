import UIKit
import AVFoundation
import PhotosUI
import UniformTypeIdentifiers
import Vision

private final class Camera {
    let session = AVCaptureSession()
    private let queue = DispatchQueue(label: "RoamConnect.Camera")

    func start(delegate: AVCaptureMetadataOutputObjectsDelegate, completion: @escaping (Bool) -> Void) {
        queue.async { [self] in
            if session.inputs.isEmpty {
                let output = AVCaptureMetadataOutput()
                guard let device = AVCaptureDevice.default(for: .video),
                      let input = try? AVCaptureDeviceInput(device: device),
                      session.canAddInput(input), session.canAddOutput(output) else {
                    DispatchQueue.main.async { completion(false) }
                    return
                }
                session.beginConfiguration()
                session.addInput(input)
                session.addOutput(output)
                output.setMetadataObjectsDelegate(delegate, queue: .main)
                output.metadataObjectTypes = [.qr]
                session.commitConfiguration()
            }
            session.startRunning()
            let running = session.isRunning
            DispatchQueue.main.async { completion(running) }
        }
    }

    func stop() {
        queue.async { [self] in session.stopRunning() }
    }
}

final class ScannerController: UIViewController, AVCaptureMetadataOutputObjectsDelegate, PHPickerViewControllerDelegate {
    var onCode: ((String) -> Void)?
    private let camera = Camera()
    private lazy var preview = AVCaptureVideoPreviewLayer(session: camera.session)
    private var finished = false
    private var choosingPhoto = false
    private var sequence = ScanSequence()
    private let tip = Theme.label("请扫自己电脑的快速连接码或可信邀请", .headline)

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = Theme.navy
        preview.videoGravity = .resizeAspectFill
        view.layer.addSublayer(preview)
        let guide = UIView()
        guide.layer.cornerRadius = 30
        guide.layer.borderColor = Theme.mint.cgColor
        guide.layer.borderWidth = 3
        var config = UIButton.Configuration.filled()
        config.title = "取消"
        config.baseBackgroundColor = Theme.navy
        config.baseForegroundColor = .white
        config.cornerStyle = .capsule
        let cancel = UIButton(configuration: config, primaryAction: UIAction { [weak self] _ in
            self?.finish(nil)
        })
        config.title = "从相册选择"
        config.image = UIImage(systemName: "photo")
        config.imagePadding = 6
        let album = UIButton(configuration: config, primaryAction: UIAction { [weak self] _ in
            self?.choosePhoto()
        })
        tip.numberOfLines = 0
        tip.textAlignment = .center
        tip.backgroundColor = Theme.navy.withAlphaComponent(0.82)
        tip.clipsToBounds = true
        tip.layer.cornerRadius = 16
        for item in [guide, cancel, album, tip] {
            item.translatesAutoresizingMaskIntoConstraints = false
            view.addSubview(item)
        }
        let safe = view.safeAreaLayoutGuide
        let size = guide.widthAnchor.constraint(equalToConstant: 320)
        size.priority = .defaultHigh
        NSLayoutConstraint.activate([
            cancel.topAnchor.constraint(equalTo: safe.topAnchor, constant: 8),
            cancel.leadingAnchor.constraint(equalTo: safe.leadingAnchor, constant: 16),
            cancel.heightAnchor.constraint(greaterThanOrEqualToConstant: 44),
            album.trailingAnchor.constraint(equalTo: safe.trailingAnchor, constant: -16),
            album.centerYAnchor.constraint(equalTo: cancel.centerYAnchor),
            album.heightAnchor.constraint(greaterThanOrEqualToConstant: 44),
            guide.centerXAnchor.constraint(equalTo: safe.centerXAnchor),
            guide.centerYAnchor.constraint(equalTo: safe.centerYAnchor), size,
            guide.widthAnchor.constraint(lessThanOrEqualTo: safe.widthAnchor, multiplier: 0.8),
            guide.heightAnchor.constraint(equalTo: guide.widthAnchor),
            guide.topAnchor.constraint(greaterThanOrEqualTo: cancel.bottomAnchor, constant: 8),
            tip.topAnchor.constraint(equalTo: guide.bottomAnchor, constant: 14),
            tip.bottomAnchor.constraint(lessThanOrEqualTo: safe.bottomAnchor, constant: -8),
            tip.centerXAnchor.constraint(equalTo: safe.centerXAnchor),
            tip.widthAnchor.constraint(equalTo: safe.widthAnchor, multiplier: 0.8),
            tip.heightAnchor.constraint(greaterThanOrEqualToConstant: 44)
        ])
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        preview.frame = view.bounds
        guard let scene = view.window?.windowScene, let connection = preview.connection else { return }
        let orientation: UIInterfaceOrientation
        if #available(iOS 26, *) { orientation = scene.effectiveGeometry.interfaceOrientation }
        else { orientation = scene.interfaceOrientation }
        if #available(iOS 17, *) {
            let angle: CGFloat
            switch orientation {
            case .landscapeLeft: angle = 180
            case .landscapeRight: angle = 0
            case .portraitUpsideDown: angle = 270
            default: angle = 90
            }
            if connection.isVideoRotationAngleSupported(angle) { connection.videoRotationAngle = angle }
        } else if let value = AVCaptureVideoOrientation(rawValue: orientation.rawValue) {
            connection.videoOrientation = value
        }
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        guard !choosingPhoto else { return }
        startCamera()
    }

    private func startCamera() {
        AVCaptureDevice.requestAccess(for: .video) { [weak self] granted in
            DispatchQueue.main.async {
                guard let self, !self.finished, !self.choosingPhoto else { return }
                guard granted else {
                    self.tip.text = "可从相册选择图片，或在设置中允许相机访问"
                    return
                }
                self.camera.start(delegate: self) { [weak self] running in
                    if running { self?.view.setNeedsLayout() }
                    else { self?.tip.text = "相机不可用，请从相册选择图片" }
                }
            }
        }
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        camera.stop()
    }

    private func choosePhoto() {
        guard !choosingPhoto else { return }
        choosingPhoto = true
        camera.stop()
        var config = PHPickerConfiguration()
        config.filter = .images
        config.selectionLimit = 1
        let picker = PHPickerViewController(configuration: config)
        picker.delegate = self
        picker.isModalInPresentation = true
        present(picker, animated: true)
    }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true) { [weak self] in
            guard let self, !self.finished else { return }
            guard let provider = results.first?.itemProvider else {
                self.choosingPhoto = false
                self.startCamera()
                return
            }
            self.tip.text = "正在识别图片…"
            provider.loadDataRepresentation(forTypeIdentifier: UTType.image.identifier) { [weak self] data, _ in
                let request = VNDetectBarcodesRequest()
                request.symbologies = [.qr]
                if let data { try? VNImageRequestHandler(data: data).perform([request]) }
                let code = request.results?.first?.payloadStringValue
                DispatchQueue.main.async {
                    guard let self, !self.finished else { return }
                    self.choosingPhoto = false
                    if let code, Connection.quick(code) != nil || Connection(code) != nil {
                        self.finish(code)
                    } else {
                        self.tip.text = code?.hasPrefix("pi-remote:part:") == true
                            ? "请改选完整的静态码，或使用相机扫描动态码" : "未识别到 Pi 连接码，请选择包含完整二维码的图片"
                        self.startCamera()
                    }
                }
            }
        }
    }

    private func finish(_ code: String?) {
        guard !finished else { return }
        finished = true
        dismiss(animated: true) { [onCode] in
            if let code { onCode?(code) }
        }
    }

    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput objects: [AVMetadataObject],
                        from connection: AVCaptureConnection) {
        guard !choosingPhoto else { return }
        if let code = (objects.first as? AVMetadataMachineReadableCodeObject)?.stringValue {
            if let result = sequence.accept(code) { finish(result) }
            else { tip.text = sequence.progress }
        }
    }
}
