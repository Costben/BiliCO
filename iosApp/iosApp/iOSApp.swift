import UIKit
import AVFAudio
import AVFoundation
import shared

@main
final class AppDelegate: UIResponder, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .moviePlayback, options: [])
        try? session.setActive(true)
        return true
    }

    func application(
        _ application: UIApplication,
        configurationForConnecting connectingSceneSession: UISceneSession,
        options: UIScene.ConnectionOptions
    ) -> UISceneConfiguration {
        let config = UISceneConfiguration(name: nil, sessionRole: connectingSceneSession.role)
        config.delegateClass = SceneDelegate.self
        return config
    }
}

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(
        _ scene: UIScene,
        willConnectTo session: UISceneSession,
        options connectionOptions: UIScene.ConnectionOptions
    ) {
        guard let windowScene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: windowScene)
        window.rootViewController = BiliCoRootViewController()
        self.window = window
        window.makeKeyAndVisible()
    }
}

/// 转场期间承载正在播放的 AVPlayerLayer，保证视频画面尺寸与 UIViewPropertyAnimator 同步插值。
private final class TransitionPlayerHostView: UIView {
    private weak var borrowedLayer: AVPlayerLayer?

    init(playerLayer: AVPlayerLayer?) {
        self.borrowedLayer = playerLayer
        super.init(frame: .zero)
        backgroundColor = .black
        clipsToBounds = true
        isUserInteractionEnabled = false
        if let playerLayer {
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            playerLayer.transform = CATransform3DIdentity
            layer.addSublayer(playerLayer)
            CATransaction.commit()
        }
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        guard let playerLayer = borrowedLayer else { return }
        if let animation = layer.animation(forKey: "bounds.size") {
            CATransaction.begin()
            CATransaction.setAnimationDuration(animation.duration)
            CATransaction.setAnimationTimingFunction(animation.timingFunction)
            playerLayer.frame = bounds
            CATransaction.commit()
        } else {
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            playerLayer.frame = bounds
            CATransaction.commit()
        }
    }
}

/// 横屏全屏独立控制器：通过 modalPresentationStyle = .fullScreen 与自定义转场接管系统真横屏方向。
private final class BiliCoLandscapeViewController: UIViewController {
    var targetOrientationMask: UIInterfaceOrientationMask
    var preferredOrientation: UIInterfaceOrientation
    var systemBarsVisible: Bool
    var statusBarDarkIcons: Bool?

    init(
        targetOrientationMask: UIInterfaceOrientationMask,
        preferredOrientation: UIInterfaceOrientation,
        systemBarsVisible: Bool,
        statusBarDarkIcons: Bool?
    ) {
        self.targetOrientationMask = targetOrientationMask
        self.preferredOrientation = preferredOrientation
        self.systemBarsVisible = systemBarsVisible
        self.statusBarDarkIcons = statusBarDarkIcons
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
    }

    override var shouldAutorotate: Bool {
        true
    }

    override var supportedInterfaceOrientations: UIInterfaceOrientationMask {
        targetOrientationMask
    }

    override var preferredInterfaceOrientationForPresentation: UIInterfaceOrientation {
        preferredOrientation
    }

    override var prefersStatusBarHidden: Bool {
        !systemBarsVisible
    }

    override var prefersHomeIndicatorAutoHidden: Bool {
        !systemBarsVisible
    }

    override var preferredStatusBarStyle: UIStatusBarStyle {
        switch statusBarDarkIcons {
        case true: return .darkContent
        case false: return .lightContent
        default: return .default
        }
    }

    override var preferredStatusBarUpdateAnimation: UIStatusBarAnimation {
        .fade
    }
}

/// 仿 YouTube iOS 的全屏转场协调器：视频容器平滑旋转放大/缩小，下方评论区顺滑外退/回位，落地后即刻生效系统真横屏。
private final class BiliCoOrientationTransition: NSObject, UIViewControllerTransitioningDelegate, UIViewControllerAnimatedTransitioning {
    weak var rootVC: BiliCoRootViewController?
    weak var landscapeVC: BiliCoLandscapeViewController?
    var fromOrientation: UIInterfaceOrientation = .portrait
    var toOrientation: UIInterfaceOrientation = .landscapeRight
    var portraitPlayerFrameInRoot: CGRect = .zero
    var portraitRootSize: CGSize = .zero
    var portraitSnapshot: UIView?
    var shouldRotateOnPresent: Bool = true
    var shouldRotateOnDismiss: Bool = true
    var onDidEnter: (() -> Void)?
    var onDidExit: (() -> Void)?

    private var isPresenting = true
    private var sceneObservation: NSKeyValueObservation?
    private var fallbackWorkItem: DispatchWorkItem?
    private weak var observedWindowScene: UIWindowScene?
    private var pendingExpectedOrientation: UIInterfaceOrientation = .unknown
    private var pendingCompletion: (() -> Void)?

    func animationController(
        forPresented presented: UIViewController,
        presenting: UIViewController,
        source: UIViewController
    ) -> UIViewControllerAnimatedTransitioning? {
        isPresenting = true
        return self
    }

    func animationController(forDismissed dismissed: UIViewController) -> UIViewControllerAnimatedTransitioning? {
        isPresenting = false
        return self
    }

    func transitionDuration(using transitionContext: UIViewControllerContextTransitioning?) -> TimeInterval {
        0.36
    }

    func animateTransition(using transitionContext: UIViewControllerContextTransitioning) {
        if isPresenting {
            animatePresent(using: transitionContext)
        } else {
            animateDismiss(using: transitionContext)
        }
    }

    private func animatePresent(using transitionContext: UIViewControllerContextTransitioning) {
        guard
            let rootVC,
            let landscapeVC,
            let toView = transitionContext.view(forKey: .to)
        else {
            transitionContext.completeTransition(false)
            return
        }

        let containerView = transitionContext.containerView
        containerView.backgroundColor = .black
        toView.frame = transitionContext.finalFrame(for: landscapeVC)
        containerView.addSubview(toView)

        rootVC.attachCompose(to: landscapeVC)
        toView.layoutIfNeeded()

        let backdropView = UIView(frame: containerView.bounds)
        backdropView.backgroundColor = .black
        containerView.addSubview(backdropView)

        let rotAngle = shouldRotateOnPresent ? rotationAngle(from: fromOrientation, to: toOrientation) : 0
        let rootSize = portraitRootSize.width > 1 && portraitRootSize.height > 1
            ? portraitRootSize
            : CGSize(width: min(containerView.bounds.width, containerView.bounds.height),
                     height: max(containerView.bounds.width, containerView.bounds.height))

        let holder = UIView()
        holder.bounds = CGRect(origin: .zero, size: rootSize)
        holder.center = CGPoint(x: containerView.bounds.midX, y: containerView.bounds.midY)
        holder.transform = CGAffineTransform(rotationAngle: -rotAngle)
        containerView.addSubview(holder)

        var detailClipView: UIView?
        if let snapshot = portraitSnapshot {
            let clipTop = max(0, portraitPlayerFrameInRoot.maxY)
            let detailClip = UIView(frame: CGRect(
                x: 0,
                y: clipTop,
                width: rootSize.width,
                height: max(0, rootSize.height - clipTop)
            ))
            detailClip.clipsToBounds = true
            snapshot.frame = CGRect(x: 0, y: -clipTop, width: rootSize.width, height: rootSize.height)
            detailClip.addSubview(snapshot)
            holder.addSubview(detailClip)
            detailClipView = detailClip
        }

        let borrowedLayer = IosFullscreenTransitionBridge.shared.borrowPlayerLayer()
        let playerHost = TransitionPlayerHostView(playerLayer: borrowedLayer)
        let startRectInHolder = portraitPlayerFrameInRoot.width > 1 && portraitPlayerFrameInRoot.height > 1
            ? portraitPlayerFrameInRoot
            : CGRect(x: 0, y: 0, width: rootSize.width, height: min(rootSize.width * 9.0 / 16.0, rootSize.height * 0.7))
        let startFrameInContainer = holder.convert(startRectInHolder, to: containerView)
        let targetFrameInContainer = containerView.bounds

        playerHost.bounds = CGRect(origin: .zero, size: startRectInHolder.size)
        playerHost.center = CGPoint(x: startFrameInContainer.midX, y: startFrameInContainer.midY)
        playerHost.transform = CGAffineTransform(rotationAngle: -rotAngle)
        containerView.addSubview(playerHost)
        playerHost.layoutIfNeeded()

        let animator = UIViewPropertyAnimator(duration: 0.36, dampingRatio: 0.90) {
            if let detailClipView {
                detailClipView.transform = CGAffineTransform(translationX: 0, y: 104).scaledBy(x: 0.96, y: 0.96)
                detailClipView.alpha = 0
            }
            playerHost.bounds = CGRect(origin: .zero, size: targetFrameInContainer.size)
            playerHost.center = CGPoint(x: targetFrameInContainer.midX, y: targetFrameInContainer.midY)
            playerHost.transform = .identity
            playerHost.layoutIfNeeded()
        }
        animator.addCompletion { [weak self] finalPosition in
            IosFullscreenTransitionBridge.shared.restorePlayerLayer()
            playerHost.removeFromSuperview()
            holder.removeFromSuperview()
            backdropView.removeFromSuperview()
            self?.portraitSnapshot = nil

            let success = finalPosition == .end && !transitionContext.transitionWasCancelled
            transitionContext.completeTransition(success)
            guard success else { return }

            let expected = self?.toOrientation ?? .landscapeRight
            let shouldRotate = self?.shouldRotateOnPresent ?? false
            self?.waitForExpectedOrientation(expected: expected, viewController: landscapeVC, shouldRotate: shouldRotate) {
                self?.onDidEnter?()
            }
        }
        animator.startAnimation()
    }

    private func animateDismiss(using transitionContext: UIViewControllerContextTransitioning) {
        guard
            let rootVC,
            let fromView = transitionContext.view(forKey: .from),
            let toView = transitionContext.view(forKey: .to)
        else {
            transitionContext.completeTransition(false)
            return
        }

        let containerView = transitionContext.containerView
        containerView.backgroundColor = .black

        let borrowedLayer = IosFullscreenTransitionBridge.shared.borrowPlayerLayer()
        let fromSizeInLandscape = fromView.bounds.size
        let startFrameInContainer = containerView.convert(fromView.bounds, from: fromView)

        let backdropView = UIView(frame: containerView.bounds)
        backdropView.backgroundColor = .black
        containerView.addSubview(backdropView)

        toView.frame = transitionContext.finalFrame(for: rootVC)
        containerView.addSubview(toView)
        rootVC.attachCompose(to: rootVC)
        toView.layoutIfNeeded()
        fromView.alpha = 0

        let targetFrame: CGRect
        if shouldRotateOnDismiss {
            if portraitPlayerFrameInRoot.width > 1 && portraitPlayerFrameInRoot.height > 1 {
                targetFrame = portraitPlayerFrameInRoot
            } else {
                let topInset = rootVC.view.safeAreaInsets.top
                let portW = toView.bounds.width
                let portH = toView.bounds.height
                targetFrame = CGRect(x: 0, y: topInset, width: portW, height: min(portW * 9.0 / 16.0, portH * 0.7))
            }
        } else {
            let splitDetailW = min(toView.bounds.width * 0.42, 420.0)
            let splitPlayerW = max(1, toView.bounds.width - splitDetailW)
            targetFrame = CGRect(x: 0, y: 0, width: splitPlayerW, height: toView.bounds.height)
        }

        var topMaskView: UIView?
        if shouldRotateOnDismiss {
            let mask = UIView(frame: CGRect(x: 0, y: 0, width: toView.bounds.width, height: targetFrame.maxY))
            mask.backgroundColor = .black
            containerView.addSubview(mask)
            topMaskView = mask
            toView.transform = CGAffineTransform(translationX: 0, y: 76)
        } else {
            toView.transform = .identity
        }
        toView.alpha = 0

        let rotAngle = shouldRotateOnDismiss ? rotationAngle(from: fromOrientation, to: toOrientation) : 0
        let playerHost = TransitionPlayerHostView(playerLayer: borrowedLayer)
        playerHost.bounds = CGRect(origin: .zero, size: fromSizeInLandscape)
        playerHost.center = CGPoint(x: startFrameInContainer.midX, y: startFrameInContainer.midY)
        playerHost.transform = CGAffineTransform(rotationAngle: rotAngle)
        containerView.addSubview(playerHost)
        playerHost.layoutIfNeeded()

        let animator = UIViewPropertyAnimator(duration: 0.36, dampingRatio: 0.90) {
            toView.transform = .identity
            playerHost.bounds = CGRect(origin: .zero, size: targetFrame.size)
            playerHost.center = CGPoint(x: targetFrame.midX, y: targetFrame.midY)
            playerHost.transform = .identity
            playerHost.layoutIfNeeded()
        }
        UIView.animate(withDuration: 0.28, delay: 0.03, options: [.curveEaseOut, .allowUserInteraction]) {
            toView.alpha = 1
        }
        animator.addCompletion { [weak self] finalPosition in
            IosFullscreenTransitionBridge.shared.restorePlayerLayer()
            toView.transform = .identity
            toView.alpha = 1
            playerHost.removeFromSuperview()
            topMaskView?.removeFromSuperview()
            backdropView.removeFromSuperview()
            fromView.alpha = 1

            let success = finalPosition == .end && !transitionContext.transitionWasCancelled
            transitionContext.completeTransition(success)
            guard success else { return }

            let shouldRotate = self?.shouldRotateOnDismiss ?? false
            let expected = shouldRotate ? (self?.fromOrientation ?? .portrait) : (self?.toOrientation ?? .landscapeRight)
            self?.waitForExpectedOrientation(expected: expected, viewController: rootVC, shouldRotate: shouldRotate) {
                self?.onDidExit?()
            }
        }
        animator.startAnimation()
    }

    private func waitForExpectedOrientation(
        expected: UIInterfaceOrientation,
        viewController: UIViewController,
        shouldRotate: Bool,
        completion: @escaping () -> Void
    ) {
        stopObserving()
        guard shouldRotate, expected != .unknown, let windowScene = viewController.view.window?.windowScene else {
            completion()
            return
        }
        if currentOrientation(windowScene: windowScene) == expected {
            completion()
            return
        }
        viewController.setNeedsUpdateOfSupportedInterfaceOrientations()
        if currentOrientation(windowScene: windowScene) == expected {
            completion()
            return
        }

        observedWindowScene = windowScene
        pendingExpectedOrientation = expected
        pendingCompletion = completion

        sceneObservation = windowScene.observe(\.effectiveGeometry, options: [.new]) { [weak self] _, _ in
            DispatchQueue.main.async {
                self?.checkObservedOrientation()
            }
        }
        let fallback = DispatchWorkItem { [weak self] in
            self?.finishOrientationWait()
        }
        fallbackWorkItem = fallback
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.25, execute: fallback)
    }

    private func checkObservedOrientation() {
        guard let windowScene = observedWindowScene else { return }
        if currentOrientation(windowScene: windowScene) == pendingExpectedOrientation {
            finishOrientationWait()
        }
    }

    private func finishOrientationWait() {
        let completion = pendingCompletion
        stopObserving()
        completion?()
    }

    func stopObserving() {
        sceneObservation?.invalidate()
        sceneObservation = nil
        fallbackWorkItem?.cancel()
        fallbackWorkItem = nil
        observedWindowScene = nil
        pendingCompletion = nil
    }

    private func currentOrientation(windowScene: UIWindowScene) -> UIInterfaceOrientation {
        windowScene.effectiveGeometry.interfaceOrientation
    }

    private func rotationAngle(from: UIInterfaceOrientation, to: UIInterfaceOrientation) -> CGFloat {
        var delta = angle(for: to) - angle(for: from)
        if delta > .pi { delta -= 2 * .pi }
        if delta < -.pi { delta += 2 * .pi }
        return delta
    }

    private func angle(for orientation: UIInterfaceOrientation) -> CGFloat {
        switch orientation {
        case .portrait: return 0
        case .landscapeRight: return .pi / 2
        case .landscapeLeft: return -.pi / 2
        case .portraitUpsideDown: return .pi
        default: return 0
        }
    }
}

final class BiliCoRootViewController: UIViewController {
    private static func initialOrientationMask() -> UIInterfaceOrientationMask {
        let defaults = UserDefaults.standard
        let key = "bilico.allow_landscape"
        let allowLandscape = defaults.bool(forKey: key)
        if allowLandscape {
            return UIDevice.current.userInterfaceIdiom == .pad ? .all : .allButUpsideDown
        }
        return .portrait
    }

    private let composeVC = MainViewControllerKt.MainViewController()
    private var orientationMask: UIInterfaceOrientationMask = BiliCoRootViewController.initialOrientationMask()
    private var forcePortraitDuringDismiss = false
    private var systemBarsVisible: Bool = true
    private var statusBarDarkIcons: Bool? = nil

    private var landscapeVC: BiliCoLandscapeViewController?
    private var orientationTransition: BiliCoOrientationTransition?
    private var isTransitioning = false
    private var pendingOrientationMask: UIInterfaceOrientationMask?
    private var lastReportedSafeArea: UIEdgeInsets = .zero
    private var lastReportedGeometryKey: String = ""

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        UIDevice.current.beginGeneratingDeviceOrientationNotifications()
        attachCompose(to: self)

        let nc = NotificationCenter.default
        nc.addObserver(
            self,
            selector: #selector(handleOrientationChanged(_:)),
            name: Notification.Name("BiliCoOrientationChanged"),
            object: nil
        )
        nc.addObserver(
            self,
            selector: #selector(handleSystemBarsChanged(_:)),
            name: Notification.Name("BiliCoSystemBarsChanged"),
            object: nil
        )
        nc.addObserver(
            self,
            selector: #selector(handleStatusBarStyleChanged(_:)),
            name: Notification.Name("BiliCoStatusBarStyleChanged"),
            object: nil
        )
        if #available(iOS 27.1, *) {
            registerForTraitChanges(UITraitCollection.systemTraitsAffectingVerticalBarEdge) { (vc: BiliCoRootViewController, _) in
                vc.notifyDuoGeometryIfChanged(force: true)
            }
        }
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        notifyDuoGeometryIfChanged(force: true)
    }

    override func viewSafeAreaInsetsDidChange() {
        super.viewSafeAreaInsetsDidChange()
        notifyDuoGeometryIfChanged(force: true)
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        notifyDuoGeometryIfChanged(force: false)
    }

    override func viewWillTransition(to size: CGSize, with coordinator: UIViewControllerTransitionCoordinator) {
        super.viewWillTransition(to: size, with: coordinator)
        coordinator.animate(alongsideTransition: nil) { [weak self] _ in
            self?.notifyDuoGeometryIfChanged(force: true)
        }
    }

    deinit {
        orientationTransition?.stopObserving()
        NotificationCenter.default.removeObserver(self)
    }

    func attachCompose(to hostVC: UIViewController) {
        if composeVC.parent === hostVC {
            composeVC.view.frame = hostVC.view.bounds
            return
        }
        composeVC.willMove(toParent: nil)
        composeVC.view.removeFromSuperview()
        composeVC.removeFromParent()
        hostVC.addChild(composeVC)
        composeVC.view.frame = hostVC.view.bounds
        composeVC.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        hostVC.view.insertSubview(composeVC.view, at: 0)
        composeVC.didMove(toParent: hostVC)
    }

    override var shouldAutorotate: Bool {
        true
    }

    override var supportedInterfaceOrientations: UIInterfaceOrientationMask {
        forcePortraitDuringDismiss ? .portrait : orientationMask
    }

    override var prefersStatusBarHidden: Bool {
        !systemBarsVisible || landscapeVC != nil
    }

    override var prefersHomeIndicatorAutoHidden: Bool {
        !systemBarsVisible || landscapeVC != nil
    }

    override var preferredStatusBarStyle: UIStatusBarStyle {
        switch statusBarDarkIcons {
        case true: return .darkContent
        case false: return .lightContent
        default: return .default
        }
    }

    override var preferredStatusBarUpdateAnimation: UIStatusBarAnimation {
        .fade
    }

    private func notifyDuoGeometryIfChanged(force: Bool) {
        let current = view.window?.safeAreaInsets ?? view.safeAreaInsets
        var edgeCode: Int32 = 0
        var occlusions = ""
        var divisions = ""
        if #available(iOS 27.1, *) {
            switch traitCollection.verticalBarEdge {
            case .leading: edgeCode = 1
            case .trailing: edgeCode = 2
            default: edgeCode = 0
            }
            let coordinateView: UIView = view.window ?? view
            occlusions = coordinateView.reservedRegions(kind: .occlusion).map { region in
                let frame = region.frame
                return "\(frame.minX),\(frame.minY),\(frame.maxX),\(frame.maxY),\(region.isActive ? 1 : 0)"
            }.joined(separator: ";")
            divisions = coordinateView.reservedRegions(kind: .division).map { region in
                let frame = region.frame
                return "\(frame.minX),\(frame.minY),\(frame.maxX),\(frame.maxY),\(region.isActive ? 1 : 0)"
            }.joined(separator: ";")
        }
        let key = "\(current.left)|\(current.top)|\(current.right)|\(current.bottom)|\(edgeCode)|\(occlusions)|\(divisions)"
        if force || current != lastReportedSafeArea || key != lastReportedGeometryKey {
            lastReportedSafeArea = current
            lastReportedGeometryKey = key
            MainViewControllerKt.updateDuoWindowGeometry(
                safeLeft: Double(current.left),
                safeTop: Double(current.top),
                safeRight: Double(current.right),
                safeBottom: Double(current.bottom),
                verticalBarEdge: edgeCode,
                occlusionsEncoded: occlusions,
                divisionsEncoded: divisions
            )
            NotificationCenter.default.post(name: Notification.Name("BiliCoSafeAreaChanged"), object: nil)
        }
    }

    @objc private func handleOrientationChanged(_ note: Notification) {
        guard let rawMask = (note.userInfo?["mask"] as? NSNumber)?.uintValue else { return }
        applyOrientationMask(UIInterfaceOrientationMask(rawValue: rawMask))
    }

    private func applyOrientationMask(_ nextMask: UIInterfaceOrientationMask) {
        if isTransitioning {
            pendingOrientationMask = nextMask
            return
        }
        if let activeLandscapeVC = landscapeVC {
            if isSingleLandscapeMask(nextMask) {
                if activeLandscapeVC.targetOrientationMask != nextMask {
                    activeLandscapeVC.targetOrientationMask = nextMask
                    activeLandscapeVC.preferredOrientation = preferredInterfaceOrientation(for: nextMask)
                    activeLandscapeVC.setNeedsUpdateOfSupportedInterfaceOrientations()
                    if let windowScene = activeLandscapeVC.view.window?.windowScene {
                        let currentBit = orientationBit(for: windowScene.effectiveGeometry.interfaceOrientation)
                        if !nextMask.contains(currentBit) {
                            windowScene.requestGeometryUpdate(.iOS(interfaceOrientations: nextMask))
                        }
                    }
                }
            } else {
                exitLandscapeFullscreen(nextNonFullscreenMask: nextMask, activeLandscapeVC: activeLandscapeVC)
            }
            return
        }

        if let windowScene = view.window?.windowScene {
            let currentOrientation = windowScene.effectiveGeometry.interfaceOrientation
            let canPresentCustomLandscape = IosFullscreenTransitionBridge.shared.useCustomTransition
                && UIDevice.current.userInterfaceIdiom != .pad
                && !currentOrientation.isLandscape
                && isSingleLandscapeMask(nextMask)
                && IosFullscreenTransitionBridge.shared.activePlayerView() != nil
                && presentedViewController == nil
            if canPresentCustomLandscape {
                enterLandscapeFullscreen(targetMask: nextMask, fromOrientation: currentOrientation)
                return
            }

            if UIDevice.current.userInterfaceIdiom != .pad
                && currentOrientation.isLandscape
                && !isSingleLandscapeMask(nextMask)
                && nextMask != .portrait
                && !UIDevice.current.orientation.isLandscape {
                orientationMask = .portrait
                setNeedsUpdateOfSupportedInterfaceOrientations()
                windowScene.requestGeometryUpdate(.iOS(interfaceOrientations: .portrait))
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { [weak self] in
                    guard let self, self.landscapeVC == nil, !self.isTransitioning,
                          self.orientationMask == .portrait else { return }
                    self.orientationMask = nextMask
                    self.setNeedsUpdateOfSupportedInterfaceOrientations()
                }
                return
            }
        }

        let maskChanged = orientationMask != nextMask
        if maskChanged {
            orientationMask = nextMask
            setNeedsUpdateOfSupportedInterfaceOrientations()
        }
        if let windowScene = view.window?.windowScene {
            let currentBit = orientationBit(for: windowScene.effectiveGeometry.interfaceOrientation)
            if !nextMask.contains(currentBit) {
                windowScene.requestGeometryUpdate(.iOS(interfaceOrientations: nextMask))
            }
        }
    }

    private func enterLandscapeFullscreen(
        targetMask: UIInterfaceOrientationMask,
        fromOrientation: UIInterfaceOrientation
    ) {
        guard let playerView = IosFullscreenTransitionBridge.shared.activePlayerView(),
              let window = view.window else {
            return
        }
        let targetOrientation = preferredInterfaceOrientation(for: targetMask)
        let playerFrame = playerView.convert(playerView.bounds, to: window)
        let snapshot = view.snapshotView(afterScreenUpdates: false)

        let nextLandscapeVC = BiliCoLandscapeViewController(
            targetOrientationMask: targetMask,
            preferredOrientation: targetOrientation,
            systemBarsVisible: systemBarsVisible,
            statusBarDarkIcons: statusBarDarkIcons
        )
        let coordinator = BiliCoOrientationTransition()
        coordinator.rootVC = self
        coordinator.landscapeVC = nextLandscapeVC
        coordinator.fromOrientation = fromOrientation
        coordinator.toOrientation = targetOrientation
        coordinator.portraitPlayerFrameInRoot = playerFrame
        coordinator.portraitRootSize = view.bounds.size
        coordinator.portraitSnapshot = snapshot
        coordinator.shouldRotateOnPresent = true
        coordinator.onDidEnter = { [weak self] in
            self?.isTransitioning = false
            self?.flushPendingOrientationMask()
        }

        isTransitioning = true
        landscapeVC = nextLandscapeVC
        orientationTransition = coordinator
        nextLandscapeVC.modalPresentationStyle = .fullScreen
        nextLandscapeVC.transitioningDelegate = coordinator
        present(nextLandscapeVC, animated: true)
    }

    private func exitLandscapeFullscreen(
        nextNonFullscreenMask: UIInterfaceOrientationMask,
        activeLandscapeVC: BiliCoLandscapeViewController
    ) {
        let shouldRotateBack = nextNonFullscreenMask == .portrait || !UIDevice.current.orientation.isLandscape
        orientationMask = nextNonFullscreenMask
        forcePortraitDuringDismiss = shouldRotateBack && nextNonFullscreenMask != .portrait

        let coordinator = orientationTransition ?? BiliCoOrientationTransition()
        coordinator.rootVC = self
        coordinator.landscapeVC = activeLandscapeVC
        if let windowScene = activeLandscapeVC.view.window?.windowScene {
            let currentLandscape = windowScene.effectiveGeometry.interfaceOrientation
            if currentLandscape.isLandscape {
                coordinator.toOrientation = currentLandscape
            }
        }
        coordinator.shouldRotateOnDismiss = shouldRotateBack
        coordinator.onDidExit = { [weak self] in
            guard let self else { return }
            self.forcePortraitDuringDismiss = false
            self.landscapeVC = nil
            self.orientationTransition = nil
            self.isTransitioning = false
            self.setNeedsUpdateOfSupportedInterfaceOrientations()
            if let windowScene = self.view.window?.windowScene {
                let currentBit = self.orientationBit(for: windowScene.effectiveGeometry.interfaceOrientation)
                if !self.orientationMask.contains(currentBit) {
                    windowScene.requestGeometryUpdate(.iOS(interfaceOrientations: self.orientationMask))
                }
            }
            UIView.animate(withDuration: 0.2) {
                self.setNeedsStatusBarAppearanceUpdate()
            }
            self.setNeedsUpdateOfHomeIndicatorAutoHidden()
            self.flushPendingOrientationMask()
        }

        isTransitioning = true
        orientationTransition = coordinator
        if activeLandscapeVC.transitioningDelegate == nil {
            activeLandscapeVC.transitioningDelegate = coordinator
        }
        activeLandscapeVC.dismiss(animated: true)
    }

    private func flushPendingOrientationMask() {
        guard let pending = pendingOrientationMask else { return }
        pendingOrientationMask = nil
        applyOrientationMask(pending)
    }

    private func isSingleLandscapeMask(_ mask: UIInterfaceOrientationMask) -> Bool {
        mask == .landscapeRight || mask == .landscapeLeft || mask == .landscape
    }

    private func preferredInterfaceOrientation(for mask: UIInterfaceOrientationMask) -> UIInterfaceOrientation {
        if mask == .landscapeLeft { return .landscapeLeft }
        if mask == .landscapeRight { return .landscapeRight }
        return .landscapeRight
    }

    private func orientationBit(for orientation: UIInterfaceOrientation) -> UIInterfaceOrientationMask {
        switch orientation {
        case .portrait: return .portrait
        case .portraitUpsideDown: return .portraitUpsideDown
        case .landscapeLeft: return .landscapeLeft
        case .landscapeRight: return .landscapeRight
        default: return []
        }
    }

    @objc private func handleSystemBarsChanged(_ note: Notification) {
        guard let visible = (note.userInfo?["visible"] as? NSNumber)?.boolValue else { return }
        if let activeLandscapeVC = landscapeVC, activeLandscapeVC.systemBarsVisible != visible {
            activeLandscapeVC.systemBarsVisible = visible
            UIView.animate(withDuration: 0.2) {
                activeLandscapeVC.setNeedsStatusBarAppearanceUpdate()
            }
            activeLandscapeVC.setNeedsUpdateOfHomeIndicatorAutoHidden()
        }
        if systemBarsVisible != visible {
            systemBarsVisible = visible
            UIView.animate(withDuration: 0.2) {
                self.setNeedsStatusBarAppearanceUpdate()
            }
            setNeedsUpdateOfHomeIndicatorAutoHidden()
        }
    }

    @objc private func handleStatusBarStyleChanged(_ note: Notification) {
        guard let raw = (note.userInfo?["darkIcons"] as? NSNumber)?.intValue else { return }
        let next: Bool? = switch raw {
        case 1: true
        case 0: false
        default: nil
        }
        if statusBarDarkIcons != next {
            statusBarDarkIcons = next
            setNeedsStatusBarAppearanceUpdate()
        }
        if let activeLandscapeVC = landscapeVC, activeLandscapeVC.statusBarDarkIcons != next {
            activeLandscapeVC.statusBarDarkIcons = next
            activeLandscapeVC.setNeedsStatusBarAppearanceUpdate()
        }
    }
}
