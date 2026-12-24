import UIKit
import AVFAudio
import AVFoundation
import shared

@main
final class AppDelegate: UIResponder, UIApplicationDelegate {
    weak var rootViewController: BiliCoRootViewController?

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

    func application(
        _ application: UIApplication,
        supportedInterfaceOrientationsFor window: UIWindow?
    ) -> UIInterfaceOrientationMask {
        guard let rootVC = rootViewController else {
            return UIDevice.current.userInterfaceIdiom == .pad ? .all : .portrait
        }
        return rootVC.supportedOrientations(for: window)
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
        window.backgroundColor = .black
        let rootVC = BiliCoRootViewController()
        (UIApplication.shared.delegate as? AppDelegate)?.rootViewController = rootVC
        window.rootViewController = rootVC
        self.window = window
        window.makeKeyAndVisible()
    }
}

private final class BiliCoLandscapeWindow: UIWindow {
    override func hitTest(_ point: CGPoint, with event: UIEvent?) -> UIView? {
        let hit = super.hitTest(point, with: event)
        return hit === self ? nil : hit
    }
}

private final class BiliCoPortraitFixingWindow: UIWindow {}

private final class BiliCoPortraitFixingViewController: UIViewController {
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { .portrait }
    override var shouldAutorotate: Bool { true }
}

private final class BiliCoLandscapeViewController: UIViewController {
    var targetMask: UIInterfaceOrientationMask = .landscapeRight
    var barsHidden: Bool = true
    var darkStatusBarIcons: Bool? = nil
    var onLayout: (() -> Void)?
    var onSafeAreaChanged: (() -> Void)?

    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { targetMask }
    override var shouldAutorotate: Bool { true }
    override var prefersStatusBarHidden: Bool { barsHidden }
    override var prefersHomeIndicatorAutoHidden: Bool { barsHidden }

    override var preferredStatusBarStyle: UIStatusBarStyle {
        switch darkStatusBarIcons {
        case true: return .darkContent
        case false: return .lightContent
        default: return .lightContent
        }
    }

    override var preferredStatusBarUpdateAnimation: UIStatusBarAnimation { .fade }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .clear
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        onLayout?()
    }

    override func viewSafeAreaInsetsDidChange() {
        super.viewSafeAreaInsetsDidChange()
        onSafeAreaChanged?()
    }
}

private final class LegacyTransitionPlayerHostView: UIView {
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

private final class BiliCoModalLandscapeViewController: UIViewController {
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

    override var shouldAutorotate: Bool { true }
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { targetOrientationMask }
    override var preferredInterfaceOrientationForPresentation: UIInterfaceOrientation { preferredOrientation }
    override var prefersStatusBarHidden: Bool { !systemBarsVisible }
    override var prefersHomeIndicatorAutoHidden: Bool { !systemBarsVisible }

    override var preferredStatusBarStyle: UIStatusBarStyle {
        switch statusBarDarkIcons {
        case true: return .darkContent
        case false: return .lightContent
        default: return .default
        }
    }

    override var preferredStatusBarUpdateAnimation: UIStatusBarAnimation { .fade }
}

private final class BiliCoOrientationTransition: NSObject, UIViewControllerTransitioningDelegate, UIViewControllerAnimatedTransitioning {
    weak var rootVC: BiliCoRootViewController?
    weak var landscapeVC: BiliCoModalLandscapeViewController?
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
            : CGSize(
                width: min(containerView.bounds.width, containerView.bounds.height),
                height: max(containerView.bounds.width, containerView.bounds.height)
            )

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
        let playerHost = LegacyTransitionPlayerHostView(playerLayer: borrowedLayer)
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
        let playerHost = LegacyTransitionPlayerHostView(playerLayer: borrowedLayer)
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

private final class TransitionPlayerHostView: UIView {
    private weak var borrowedLayer: AVPlayerLayer?
    let danmakuOverlayView: UIView?

    init(playerLayer: AVPlayerLayer?, danmakuOverlayView: UIView?) {
        self.borrowedLayer = playerLayer
        self.danmakuOverlayView = danmakuOverlayView
        super.init(frame: .zero)
        backgroundColor = .black
        clipsToBounds = true
        isUserInteractionEnabled = false
        if let playerLayer {
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            playerLayer.actions = nil
            playerLayer.transform = CATransform3DIdentity
            layer.addSublayer(playerLayer)
            CATransaction.commit()
        }
        if let danmakuOverlayView {
            addSubview(danmakuOverlayView)
        }
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    func prepareForRestore() {
        borrowedLayer?.removeAllAnimations()
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        guard let playerLayer = borrowedLayer else { return }
        let newBounds = bounds
        let newPosition = CGPoint(x: bounds.midX, y: bounds.midY)
        let oldBounds = playerLayer.presentation()?.bounds ?? playerLayer.bounds
        let oldPosition = playerLayer.presentation()?.position ?? playerLayer.position
        let rawAnim = layer.animation(forKey: "bounds.size")
            ?? layer.animation(forKey: "bounds")
            ?? layer.animation(forKey: "position")
        if let spring = rawAnim as? CASpringAnimation {
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            playerLayer.bounds = newBounds
            playerLayer.position = newPosition
            CATransaction.commit()
            if oldBounds != newBounds || oldPosition != newPosition {
                let boundsAnim = CASpringAnimation(keyPath: "bounds")
                boundsAnim.mass = spring.mass
                boundsAnim.stiffness = spring.stiffness
                boundsAnim.damping = spring.damping
                boundsAnim.initialVelocity = spring.initialVelocity
                boundsAnim.duration = spring.duration
                boundsAnim.timingFunction = spring.timingFunction
                boundsAnim.fromValue = NSValue(cgRect: oldBounds)
                boundsAnim.toValue = NSValue(cgRect: newBounds)
                playerLayer.add(boundsAnim, forKey: "bounds")

                let posAnim = CASpringAnimation(keyPath: "position")
                posAnim.mass = spring.mass
                posAnim.stiffness = spring.stiffness
                posAnim.damping = spring.damping
                posAnim.initialVelocity = spring.initialVelocity
                posAnim.duration = spring.duration
                posAnim.timingFunction = spring.timingFunction
                posAnim.fromValue = NSValue(cgPoint: oldPosition)
                posAnim.toValue = NSValue(cgPoint: newPosition)
                playerLayer.add(posAnim, forKey: "position")
            }
        } else if let rawAnim {
            CATransaction.begin()
            CATransaction.setAnimationDuration(rawAnim.duration)
            CATransaction.setAnimationTimingFunction(rawAnim.timingFunction)
            playerLayer.frame = newBounds
            CATransaction.commit()
        } else {
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            playerLayer.frame = newBounds
            CATransaction.commit()
        }
    }
}

private final class ActiveHandoffCover {
    let expectedIsLandscape: Bool
    var animationCompleted: Bool = false
    let backdropView: UIView?
    let detailView: UIView?
    let playerHost: TransitionPlayerHostView?
    let fadeOutDetailOnRelease: Bool
    let targetLandscapeMask: UIInterfaceOrientationMask?
    let finalMask: UIInterfaceOrientationMask?
    var timeoutWorkItem: DispatchWorkItem?
    var releasing: Bool = false
    var released: Bool = false

    init(
        expectedIsLandscape: Bool,
        backdropView: UIView?,
        detailView: UIView?,
        playerHost: TransitionPlayerHostView?,
        fadeOutDetailOnRelease: Bool,
        targetLandscapeMask: UIInterfaceOrientationMask? = nil,
        finalMask: UIInterfaceOrientationMask? = nil
    ) {
        self.expectedIsLandscape = expectedIsLandscape
        self.backdropView = backdropView
        self.detailView = detailView
        self.playerHost = playerHost
        self.fadeOutDetailOnRelease = fadeOutDetailOnRelease
        self.targetLandscapeMask = targetLandscapeMask
        self.finalMask = finalMask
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

    private var modalLandscapeVC: BiliCoModalLandscapeViewController?
    private var orientationTransition: BiliCoOrientationTransition?

    private var landscapeWindow: BiliCoLandscapeWindow?
    private var landscapeVC: BiliCoLandscapeViewController?
    private var fixingWindow: BiliCoPortraitFixingWindow?
    private var inDualWindowLandscape: Bool = false
    private var dualWindowLockedPortrait: Bool = false
    private var targetLandscapeOrientation: UIInterfaceOrientation = .portrait
    private var activeAnimator: UIViewPropertyAnimator?
    private var activeHandoffCover: ActiveHandoffCover?
    private var savedPortraitRootSize: CGSize = .zero
    private var savedPortraitPlayerFrame: CGRect = .zero
    private var savedPortraitDetailSnapshot: UIView?
    private weak var savedPortraitPlayerItem: AVPlayerItem?
    private var savedPortraitIsDark: Bool = false
    private var lastCommittedIsLandscape: Bool?
    private var isTransitioning: Bool = false
    private var pendingOrientationMask: UIInterfaceOrientationMask?
    private var lastReportedSafeArea: UIEdgeInsets = .zero
    private var lastReportedGeometryKey: String = ""

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        UIDevice.current.beginGeneratingDeviceOrientationNotifications()
        attachCompose(to: self)

        IosFullscreenTransitionBridge.shared.onStageOrientationCommitted = { [weak self] committedLandscape in
            let isLandscape = committedLandscape.boolValue
            let work = {
                guard let self else { return }
                self.lastCommittedIsLandscape = isLandscape
                guard let cover = self.activeHandoffCover,
                      cover.animationCompleted,
                      cover.expectedIsLandscape == isLandscape else { return }
                self.tryFinishHandoff(cover)
            }
            if Thread.isMainThread {
                work()
            } else {
                DispatchQueue.main.async(execute: work)
            }
        }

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
        if isTransitioning || inDualWindowLandscape { return }
        notifyDuoGeometryIfChanged(force: true)
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        if isTransitioning || inDualWindowLandscape { return }
        notifyDuoGeometryIfChanged(force: false)
    }

    override func viewWillTransition(to size: CGSize, with coordinator: UIViewControllerTransitionCoordinator) {
        super.viewWillTransition(to: size, with: coordinator)
        coordinator.animate(alongsideTransition: nil) { [weak self] _ in
            guard let self, !self.isTransitioning, !self.inDualWindowLandscape else { return }
            self.notifyDuoGeometryIfChanged(force: true)
        }
    }

    deinit {
        orientationTransition?.stopObserving()
        activeAnimator?.stopAnimation(true)
        if let cover = activeHandoffCover {
            finalizeReleaseHandoffCover(cover)
        }
        landscapeWindow?.isHidden = true
        landscapeWindow?.rootViewController = nil
        landscapeWindow = nil
        landscapeVC = nil
        fixingWindow?.isHidden = true
        fixingWindow?.rootViewController = nil
        fixingWindow = nil
        IosFullscreenTransitionBridge.shared.onStageOrientationCommitted = nil
        NotificationCenter.default.removeObserver(self)
    }

    func supportedOrientations(for window: UIWindow?) -> UIInterfaceOrientationMask {
        if let lw = landscapeWindow, window === lw {
            return mask(for: targetLandscapeOrientation)
        }
        if let fw = fixingWindow, window === fw {
            return .portrait
        }
        if dualWindowLockedPortrait {
            return .portrait
        }
        return UIDevice.current.userInterfaceIdiom == .pad ? .all : .allButUpsideDown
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

    override var shouldAutorotate: Bool { true }

    override var supportedInterfaceOrientations: UIInterfaceOrientationMask {
        (forcePortraitDuringDismiss || dualWindowLockedPortrait) ? .portrait : orientationMask
    }

    override var prefersStatusBarHidden: Bool {
        !systemBarsVisible || modalLandscapeVC != nil
    }

    override var prefersHomeIndicatorAutoHidden: Bool {
        !systemBarsVisible || modalLandscapeVC != nil
    }

    override var preferredStatusBarStyle: UIStatusBarStyle {
        switch statusBarDarkIcons {
        case true: return .darkContent
        case false: return .lightContent
        default: return .default
        }
    }

    override var preferredStatusBarUpdateAnimation: UIStatusBarAnimation { .fade }

    private func ensureLandscapeWindow() -> (BiliCoLandscapeWindow, BiliCoLandscapeViewController)? {
        if let lw = landscapeWindow, let lvc = landscapeVC {
            return (lw, lvc)
        }
        guard let ws = view.window?.windowScene else { return nil }
        let lw = BiliCoLandscapeWindow(windowScene: ws)
        lw.backgroundColor = .clear
        lw.windowLevel = .statusBar - 1
        lw.isHidden = true
        let lvc = BiliCoLandscapeViewController()
        lvc.barsHidden = !systemBarsVisible
        lvc.darkStatusBarIcons = statusBarDarkIcons
        lvc.onLayout = { [weak self] in
            guard let self else { return }
            if let cover = self.activeHandoffCover,
               cover.expectedIsLandscape,
               cover.animationCompleted {
                self.tryFinishHandoff(cover)
            }
            if self.inDualWindowLandscape && !self.isTransitioning {
                self.notifyDuoGeometryIfChanged(force: false)
            }
        }
        lvc.onSafeAreaChanged = { [weak self] in
            guard let self, self.inDualWindowLandscape, !self.isTransitioning else { return }
            self.notifyDuoGeometryIfChanged(force: true)
        }
        lw.rootViewController = lvc
        landscapeWindow = lw
        landscapeVC = lvc
        return (lw, lvc)
    }

    private func notifyDuoGeometryIfChanged(force: Bool) {
        let hostView: UIView
        let activeWindow: UIWindow?
        let activeTraitCollection: UITraitCollection
        if inDualWindowLandscape, let lw = landscapeWindow, let lvc = landscapeVC, !lw.isHidden {
            hostView = lvc.view
            activeWindow = lw
            activeTraitCollection = lvc.traitCollection
        } else {
            hostView = view
            activeWindow = view.window
            activeTraitCollection = traitCollection
        }
        let current = activeWindow?.safeAreaInsets ?? hostView.safeAreaInsets
        var edgeCode: Int32 = 0
        var occlusions = ""
        var divisions = ""
        if #available(iOS 27.1, *) {
            switch activeTraitCollection.verticalBarEdge {
            case .leading: edgeCode = 1
            case .trailing: edgeCode = 2
            default: edgeCode = 0
            }
            let coordinateView: UIView = activeWindow ?? hostView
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

        if let activeModalVC = modalLandscapeVC {
            if isSingleLandscapeMask(nextMask) {
                if activeModalVC.targetOrientationMask != nextMask {
                    activeModalVC.targetOrientationMask = nextMask
                    activeModalVC.preferredOrientation = landscapeOrientation(for: nextMask)
                    activeModalVC.setNeedsUpdateOfSupportedInterfaceOrientations()
                    if let windowScene = activeModalVC.view.window?.windowScene {
                        let currentBit = orientationBit(for: windowScene.effectiveGeometry.interfaceOrientation)
                        if !nextMask.contains(currentBit) {
                            windowScene.requestGeometryUpdate(.iOS(interfaceOrientations: nextMask))
                        }
                    }
                }
            } else {
                exitModalLandscapeFullscreen(nextNonFullscreenMask: nextMask, activeLandscapeVC: activeModalVC)
            }
            return
        }

        if let windowScene = view.window?.windowScene {
            if inDualWindowLandscape {
                if isSingleLandscapeMask(nextMask) {
                    let nextOrientation = landscapeOrientation(for: nextMask)
                    if nextOrientation != targetLandscapeOrientation {
                        flipDualWindowLandscape(to: nextOrientation)
                    }
                    return
                }
                let shouldExit = nextMask == .portrait || !UIDevice.current.orientation.isLandscape
                if shouldExit {
                    exitDualWindowLandscape(finalMask: nextMask, windowScene: windowScene)
                    return
                }
                orientationMask = nextMask
                return
            }

            let mode = IosFullscreenTransitionBridge.shared.transitionMode
            let currentOrientation = windowScene.effectiveGeometry.interfaceOrientation
            let canCustomPhone = UIDevice.current.userInterfaceIdiom != .pad
                && IosFullscreenTransitionBridge.shared.activePlayerView() != nil
                && !currentOrientation.isLandscape
                && isSingleLandscapeMask(nextMask)

            if canCustomPhone && mode == 0 && presentedViewController == nil {
                enterModalLandscapeFullscreen(targetMask: nextMask, fromOrientation: currentOrientation)
                return
            }

            if canCustomPhone && mode == 3 {
                enterDualWindowLandscape(
                    targetOrientation: landscapeOrientation(for: nextMask),
                    windowScene: windowScene
                )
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
                    guard let self, self.modalLandscapeVC == nil, !self.isTransitioning, !self.inDualWindowLandscape,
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

    private func enterModalLandscapeFullscreen(
        targetMask: UIInterfaceOrientationMask,
        fromOrientation: UIInterfaceOrientation
    ) {
        guard let playerView = IosFullscreenTransitionBridge.shared.activePlayerView(),
              let window = view.window else {
            return
        }
        let targetOrientation = landscapeOrientation(for: targetMask)
        let playerFrame = playerView.convert(playerView.bounds, to: window)
        let snapshot = view.snapshotView(afterScreenUpdates: false)

        let nextLandscapeVC = BiliCoModalLandscapeViewController(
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
        modalLandscapeVC = nextLandscapeVC
        orientationTransition = coordinator
        nextLandscapeVC.modalPresentationStyle = .fullScreen
        nextLandscapeVC.transitioningDelegate = coordinator
        present(nextLandscapeVC, animated: true)
    }

    private func exitModalLandscapeFullscreen(
        nextNonFullscreenMask: UIInterfaceOrientationMask,
        activeLandscapeVC: BiliCoModalLandscapeViewController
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
            self.modalLandscapeVC = nil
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

    private func enterDualWindowLandscape(
        targetOrientation: UIInterfaceOrientation,
        windowScene: UIWindowScene
    ) {
        guard let srcWin = view.window,
              ensureLandscapeWindow() != nil else { return }

        if let stale = activeHandoffCover {
            finalizeReleaseHandoffCover(stale)
        }
        activeAnimator?.stopAnimation(true)
        lastCommittedIsLandscape = nil
        isTransitioning = true
        dualWindowLockedPortrait = true
        targetLandscapeOrientation = targetOrientation
        let targetMask = mask(for: targetOrientation)

        let rootSize = srcWin.bounds.size
        var portraitPlayerFrame: CGRect = .zero
        if let playerView = IosFullscreenTransitionBridge.shared.activePlayerView() {
            let converted = playerView.convert(playerView.bounds, to: srcWin)
            if converted.width > 1 && converted.height > 1 {
                portraitPlayerFrame = converted
            }
        }
        if portraitPlayerFrame.width <= 1 || portraitPlayerFrame.height <= 1 {
            let topInset = max(srcWin.safeAreaInsets.top, 59.0)
            portraitPlayerFrame = CGRect(
                x: 0,
                y: topInset,
                width: rootSize.width,
                height: min(rootSize.width * 9.0 / 16.0, rootSize.height * 0.7)
            )
        }
        savedPortraitRootSize = rootSize
        savedPortraitPlayerFrame = portraitPlayerFrame
        savedPortraitIsDark = traitCollection.userInterfaceStyle == .dark

        var dmClipView: UIView?
        if let metalView = findMetalOverlayView(in: composeVC.view),
           metalView.bounds.size.width > 0,
           metalView.bounds.size.height > 0,
           let snapshot = metalView.snapshotView(afterScreenUpdates: false) {
            snapshot.isOpaque = false
            snapshot.backgroundColor = .clear
            snapshot.isUserInteractionEnabled = false
            let clip = UIView(frame: CGRect(origin: .zero, size: portraitPlayerFrame.size))
            clip.clipsToBounds = true
            clip.backgroundColor = .clear
            clip.isUserInteractionEnabled = false
            snapshot.frame = CGRect(
                x: -portraitPlayerFrame.minX,
                y: -portraitPlayerFrame.minY,
                width: rootSize.width,
                height: rootSize.height
            )
            clip.addSubview(snapshot)
            dmClipView = clip
        }

        let clipTop = max(0, portraitPlayerFrame.maxY)
        var detailHolder: UIView?
        if clipTop < rootSize.height,
           let snapshot = composeVC.view.snapshotView(afterScreenUpdates: false) {
            savedPortraitDetailSnapshot = snapshot
            let holder = makePortraitDetailHolder(
                rootSize: rootSize,
                clipTop: clipTop,
                snapshot: snapshot,
                useSkeleton: false
            )
            holder.frame = srcWin.bounds
            detailHolder = holder
        } else {
            savedPortraitDetailSnapshot = nil
        }

        CATransaction.begin()
        CATransaction.setDisableActions(true)

        let scrimView = UIView(frame: srcWin.bounds)
        scrimView.backgroundColor = .black
        scrimView.isUserInteractionEnabled = false
        srcWin.addSubview(scrimView)

        if let detailHolder {
            srcWin.addSubview(detailHolder)
        }

        let borrowedLayer = IosFullscreenTransitionBridge.shared.borrowPlayerLayer()
        savedPortraitPlayerItem = borrowedLayer?.player?.currentItem

        let playerHost = TransitionPlayerHostView(playerLayer: borrowedLayer, danmakuOverlayView: dmClipView)
        playerHost.bounds = CGRect(origin: .zero, size: portraitPlayerFrame.size)
        playerHost.center = CGPoint(x: portraitPlayerFrame.midX, y: portraitPlayerFrame.midY)
        playerHost.transform = .identity
        srcWin.addSubview(playerHost)
        playerHost.layoutIfNeeded()

        CATransaction.commit()

        let cover = ActiveHandoffCover(
            expectedIsLandscape: true,
            backdropView: scrimView,
            detailView: detailHolder,
            playerHost: playerHost,
            fadeOutDetailOnRelease: false,
            targetLandscapeMask: targetMask
        )
        activeHandoffCover = cover

        let maxSide = max(rootSize.width, rootSize.height)
        let minSide = min(rootSize.width, rootSize.height)
        let landCenter = CGPoint(x: minSide * 0.5, y: maxSide * 0.5)
        let landBounds = CGRect(origin: .zero, size: CGSize(width: maxSide, height: minSide))
        let rotAngle = angle(for: targetOrientation)
        let dmScale = min(maxSide / max(portraitPlayerFrame.width, 1), minSide / max(portraitPlayerFrame.height, 1))

        let animator = UIViewPropertyAnimator(duration: 0.34, dampingRatio: 0.92) {
            playerHost.bounds = landBounds
            playerHost.center = landCenter
            playerHost.transform = CGAffineTransform(rotationAngle: rotAngle)
            playerHost.layoutIfNeeded()
            if let dmClipView {
                dmClipView.center = CGPoint(x: maxSide * 0.5, y: minSide * 0.5)
                dmClipView.transform = CGAffineTransform(scaleX: dmScale, y: dmScale)
            }
        }
        activeAnimator = animator

        if let dmClipView {
            UIView.animate(
                withDuration: 0.18,
                delay: 0.14,
                options: [.beginFromCurrentState, .curveEaseOut]
            ) {
                dmClipView.alpha = 0.0
            }
        }

        animator.addCompletion { [weak self] _ in
            guard let self else { return }
            self.activeAnimator = nil
            guard let lw = self.landscapeWindow, let lvc = self.landscapeVC else {
                self.finalizeReleaseHandoffCover(cover)
                self.isTransitioning = false
                self.dualWindowLockedPortrait = false
                return
            }

            CATransaction.begin()
            CATransaction.setDisableActions(true)
            UIView.performWithoutAnimation {
                cover.detailView?.removeFromSuperview()
                lvc.targetMask = targetMask
                lvc.barsHidden = true
                lvc.darkStatusBarIcons = false
                lw.backgroundColor = .black
                lw.isHidden = false
                lw.makeKeyAndVisible()
                self.setNeedsUpdateOfSupportedInterfaceOrientations()
                lvc.setNeedsUpdateOfSupportedInterfaceOrientations()
                lw.layoutIfNeeded()

                self.composeVC.view.alpha = 0.0
                self.attachCompose(to: lvc)
                self.composeVC.view.frame = lvc.view.bounds
                self.composeVC.view.layoutIfNeeded()

                playerHost.removeFromSuperview()
                playerHost.transform = .identity
                playerHost.frame = lvc.view.bounds
                playerHost.autoresizingMask = [.flexibleWidth, .flexibleHeight]
                lvc.view.addSubview(playerHost)
                playerHost.layoutIfNeeded()
                lvc.view.layoutIfNeeded()
            }
            CATransaction.commit()

            cover.animationCompleted = true
            self.tryFinishHandoff(cover)
            let timeout = DispatchWorkItem { [weak self, weak cover] in
                guard let self, let cover else { return }
                self.completeEnterDualWindowHandoff(cover)
            }
            cover.timeoutWorkItem = timeout
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.6, execute: timeout)
        }
        animator.startAnimation()
    }

    private func flipDualWindowLandscape(to nextOrientation: UIInterfaceOrientation) {
        guard let lvc = landscapeVC else { return }
        targetLandscapeOrientation = nextOrientation
        let nextMask = mask(for: nextOrientation)
        lvc.targetMask = nextMask
        lvc.setNeedsUpdateOfSupportedInterfaceOrientations()
        view.window?.windowScene?.requestGeometryUpdate(.iOS(interfaceOrientations: nextMask))
    }

    private func exitDualWindowLandscape(
        finalMask: UIInterfaceOrientationMask,
        windowScene: UIWindowScene
    ) {
        guard let srcWin = view.window,
              let lw = landscapeWindow,
              let lvc = landscapeVC else { return }

        if let stale = activeHandoffCover {
            finalizeReleaseHandoffCover(stale)
        }
        activeAnimator?.stopAnimation(true)
        lastCommittedIsLandscape = nil
        isTransitioning = true
        dualWindowLockedPortrait = true

        let exitingOrientation = targetLandscapeOrientation
        let landSize = lw.bounds.size
        let srcSize = srcWin.bounds.size
        let maxSide = max(srcSize.width, srcSize.height)
        let minSide = min(srcSize.width, srcSize.height)
        let portraitSize = savedPortraitRootSize.width > 1 && savedPortraitRootSize.height > 1
            ? savedPortraitRootSize
            : CGSize(width: minSide, height: maxSide)
        let targetFrame: CGRect
        if savedPortraitPlayerFrame.width > 1 && savedPortraitPlayerFrame.height > 1 {
            targetFrame = savedPortraitPlayerFrame
        } else {
            let topInset = max(srcWin.safeAreaInsets.top, 59.0)
            targetFrame = CGRect(
                x: 0,
                y: topInset,
                width: portraitSize.width,
                height: min(portraitSize.width * 9.0 / 16.0, portraitSize.height * 0.7)
            )
        }

        var dmClipView: UIView?
        if let metalView = findMetalOverlayView(in: composeVC.view),
           metalView.bounds.size.width > 0,
           metalView.bounds.size.height > 0,
           let snapshot = metalView.snapshotView(afterScreenUpdates: false) {
            snapshot.isOpaque = false
            snapshot.backgroundColor = .clear
            snapshot.isUserInteractionEnabled = false
            let clip = UIView(frame: CGRect(origin: .zero, size: landSize))
            clip.clipsToBounds = true
            clip.backgroundColor = .clear
            clip.isUserInteractionEnabled = false
            snapshot.frame = CGRect(origin: .zero, size: landSize)
            clip.addSubview(snapshot)
            dmClipView = clip
        }

        CATransaction.begin()
        CATransaction.setDisableActions(true)

        let borrowedLayer = IosFullscreenTransitionBridge.shared.borrowPlayerLayer()
        let currentItem = borrowedLayer?.player?.currentItem
        let reuseSnapshot = savedPortraitPlayerItem != nil
            && currentItem != nil
            && savedPortraitPlayerItem === currentItem
            && savedPortraitDetailSnapshot != nil

        let scrimView = UIView(frame: srcWin.bounds)
        scrimView.backgroundColor = .black
        scrimView.isUserInteractionEnabled = false
        srcWin.addSubview(scrimView)

        let detailHolder = makePortraitDetailHolder(
            rootSize: portraitSize,
            clipTop: max(0, targetFrame.maxY),
            snapshot: reuseSnapshot ? savedPortraitDetailSnapshot : nil,
            useSkeleton: !reuseSnapshot
        )
        detailHolder.frame = srcWin.bounds
        detailHolder.alpha = 1.0
        srcWin.addSubview(detailHolder)

        let playerHost = TransitionPlayerHostView(playerLayer: borrowedLayer, danmakuOverlayView: dmClipView)
        if srcSize.width > srcSize.height {
            playerHost.bounds = CGRect(origin: .zero, size: srcSize)
            playerHost.center = CGPoint(x: srcSize.width * 0.5, y: srcSize.height * 0.5)
            playerHost.transform = .identity
        } else {
            playerHost.bounds = CGRect(origin: .zero, size: CGSize(width: maxSide, height: minSide))
            playerHost.center = CGPoint(x: minSide * 0.5, y: maxSide * 0.5)
            playerHost.transform = CGAffineTransform(rotationAngle: angle(for: exitingOrientation))
        }
        srcWin.addSubview(playerHost)
        playerHost.layoutIfNeeded()

        composeVC.view.alpha = 1.0
        attachCompose(to: self)
        composeVC.view.frame = view.bounds
        composeVC.view.layoutIfNeeded()

        targetLandscapeOrientation = .portrait
        lvc.targetMask = .portrait
        lw.backgroundColor = .clear

        UIView.performWithoutAnimation {
            let fw = BiliCoPortraitFixingWindow(windowScene: windowScene)
            fw.windowLevel = .normal - 1
            fw.backgroundColor = .clear
            let fvc = BiliCoPortraitFixingViewController()
            fw.rootViewController = fvc
            self.fixingWindow = fw
            fw.isHidden = false
            fw.makeKeyAndVisible()
            fvc.setNeedsUpdateOfSupportedInterfaceOrientations()
            lw.isHidden = true
            srcWin.makeKeyAndVisible()
            fw.isHidden = true
            fw.rootViewController = nil
            self.fixingWindow = nil
        }

        inDualWindowLandscape = false
        UIView.performWithoutAnimation {
            setNeedsUpdateOfSupportedInterfaceOrientations()
            setNeedsStatusBarAppearanceUpdate()
            setNeedsUpdateOfHomeIndicatorAutoHidden()
        }

        CATransaction.commit()

        let cover = ActiveHandoffCover(
            expectedIsLandscape: false,
            backdropView: scrimView,
            detailView: detailHolder,
            playerHost: playerHost,
            fadeOutDetailOnRelease: !reuseSnapshot,
            finalMask: finalMask
        )
        activeHandoffCover = cover

        let dmScale = min(targetFrame.width / max(landSize.width, 1), targetFrame.height / max(landSize.height, 1))
        let animator = UIViewPropertyAnimator(duration: 0.34, dampingRatio: 0.92) {
            playerHost.transform = .identity
            playerHost.bounds = CGRect(origin: .zero, size: targetFrame.size)
            playerHost.center = CGPoint(x: targetFrame.midX, y: targetFrame.midY)
            playerHost.layoutIfNeeded()
            if let dmClipView {
                dmClipView.center = CGPoint(x: targetFrame.width * 0.5, y: targetFrame.height * 0.5)
                dmClipView.transform = CGAffineTransform(scaleX: dmScale, y: dmScale)
            }
        }
        activeAnimator = animator

        if let dmClipView {
            UIView.animate(
                withDuration: 0.16,
                delay: 0.14,
                options: [.beginFromCurrentState, .curveEaseOut]
            ) {
                dmClipView.alpha = 0.0
            }
        }

        animator.addCompletion { [weak self] _ in
            guard let self else { return }
            self.activeAnimator = nil
            cover.animationCompleted = true
            self.tryFinishHandoff(cover)
            let timeout = DispatchWorkItem { [weak self, weak cover] in
                guard let self, let cover else { return }
                self.completeExitDualWindowHandoff(cover)
            }
            cover.timeoutWorkItem = timeout
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.6, execute: timeout)
        }
        animator.startAnimation()
    }

    private func tryFinishHandoff(_ cover: ActiveHandoffCover) {
        guard !cover.released, cover.animationCompleted else { return }
        if cover.expectedIsLandscape {
            guard let lw = landscapeWindow,
                  let lvc = landscapeVC,
                  lvc.view.bounds.width > lvc.view.bounds.height else { return }
            if let host = cover.playerHost, host.superview !== lvc.view {
                CATransaction.begin()
                CATransaction.setDisableActions(true)
                host.removeFromSuperview()
                host.transform = .identity
                host.bounds = lvc.view.bounds
                host.center = CGPoint(x: lvc.view.bounds.midX, y: lvc.view.bounds.midY)
                host.autoresizingMask = [.flexibleWidth, .flexibleHeight]
                lvc.view.addSubview(host)
                host.layoutIfNeeded()
                lw.backgroundColor = .black
                CATransaction.commit()
            }
            guard lastCommittedIsLandscape == true else { return }
            completeEnterDualWindowHandoff(cover)
        } else {
            guard lastCommittedIsLandscape == false else { return }
            completeExitDualWindowHandoff(cover)
        }
    }

    private func completeEnterDualWindowHandoff(_ cover: ActiveHandoffCover) {
        guard !cover.released else { return }
        cover.released = true
        cover.timeoutWorkItem?.cancel()
        cover.timeoutWorkItem = nil
        if activeHandoffCover === cover {
            activeHandoffCover = nil
        }

        CATransaction.begin()
        CATransaction.setDisableActions(true)
        if let lw = landscapeWindow {
            lw.backgroundColor = .black
        }
        if let lvc = landscapeVC {
            lvc.barsHidden = !systemBarsVisible
            lvc.darkStatusBarIcons = statusBarDarkIcons
            composeVC.view.frame = lvc.view.bounds
            composeVC.view.layoutIfNeeded()
        }
        composeVC.view.alpha = 1.0
        cover.playerHost?.prepareForRestore()
        if cover.playerHost != nil {
            IosFullscreenTransitionBridge.shared.restorePlayerLayer()
        }
        cover.playerHost?.removeFromSuperview()
        cover.detailView?.removeFromSuperview()
        cover.backdropView?.removeFromSuperview()
        CATransaction.commit()

        inDualWindowLandscape = true
        isTransitioning = false
        landscapeVC?.setNeedsStatusBarAppearanceUpdate()
        landscapeVC?.setNeedsUpdateOfHomeIndicatorAutoHidden()
        notifyDuoGeometryIfChanged(force: true)
        flushPendingOrientationMask()
    }

    private func completeExitDualWindowHandoff(_ cover: ActiveHandoffCover) {
        guard !cover.released, !cover.releasing else { return }
        cover.timeoutWorkItem?.cancel()
        cover.timeoutWorkItem = nil

        CATransaction.begin()
        CATransaction.setDisableActions(true)
        composeVC.view.alpha = 1.0
        composeVC.view.frame = view.bounds
        composeVC.view.layoutIfNeeded()
        cover.playerHost?.prepareForRestore()
        if cover.playerHost != nil {
            IosFullscreenTransitionBridge.shared.restorePlayerLayer()
        }
        cover.playerHost?.removeFromSuperview()
        cover.backdropView?.removeFromSuperview()
        CATransaction.commit()

        let finishState = { [weak self, weak cover] in
            guard let self, let cover, !cover.released else { return }
            cover.released = true
            cover.releasing = false
            if self.activeHandoffCover === cover {
                self.activeHandoffCover = nil
            }
            cover.detailView?.removeFromSuperview()
            self.dualWindowLockedPortrait = false
            self.isTransitioning = false
            if let finalMask = cover.finalMask {
                self.orientationMask = finalMask
            }
            self.setNeedsUpdateOfSupportedInterfaceOrientations()
            self.notifyDuoGeometryIfChanged(force: true)
            UIView.animate(withDuration: 0.2) {
                self.setNeedsStatusBarAppearanceUpdate()
            }
            self.setNeedsUpdateOfHomeIndicatorAutoHidden()
            self.flushPendingOrientationMask()
        }

        if cover.fadeOutDetailOnRelease, let detail = cover.detailView {
            cover.releasing = true
            UIView.animate(withDuration: 0.18, delay: 0, options: [.curveEaseOut]) {
                detail.alpha = 0.0
            } completion: { _ in
                finishState()
            }
        } else {
            finishState()
        }
    }

    private func finalizeReleaseHandoffCover(_ cover: ActiveHandoffCover) {
        guard !cover.released else { return }
        cover.released = true
        cover.releasing = false
        cover.timeoutWorkItem?.cancel()
        cover.timeoutWorkItem = nil
        if activeHandoffCover === cover {
            activeHandoffCover = nil
        }
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        composeVC.view.alpha = 1.0
        cover.playerHost?.prepareForRestore()
        if cover.playerHost != nil {
            IosFullscreenTransitionBridge.shared.restorePlayerLayer()
        }
        cover.playerHost?.removeFromSuperview()
        cover.detailView?.removeFromSuperview()
        cover.backdropView?.removeFromSuperview()
        CATransaction.commit()
    }

    private func findMetalOverlayView(in root: UIView) -> UIView? {
        for subview in root.subviews.reversed() {
            if subview.layer is CAMetalLayer && !subview.isOpaque && !subview.isHidden && subview.alpha > 0.01 {
                return subview
            }
            if let nested = findMetalOverlayView(in: subview) {
                return nested
            }
        }
        return nil
    }

    private func makePortraitDetailHolder(
        rootSize: CGSize,
        clipTop: CGFloat,
        snapshot: UIView?,
        useSkeleton: Bool
    ) -> UIView {
        let holder = UIView(frame: CGRect(origin: .zero, size: rootSize))
        holder.backgroundColor = .clear
        holder.isUserInteractionEnabled = false

        let clampedTop = min(max(0, clipTop), rootSize.height)
        let contentHeight = max(0, rootSize.height - clampedTop)
        guard contentHeight > 1 else { return holder }

        let detailClip = UIView(frame: CGRect(
            x: 0,
            y: clampedTop,
            width: rootSize.width,
            height: contentHeight
        ))
        detailClip.clipsToBounds = true
        detailClip.isUserInteractionEnabled = false

        if !useSkeleton, let snapshot {
            snapshot.removeFromSuperview()
            snapshot.frame = CGRect(x: 0, y: -clampedTop, width: rootSize.width, height: rootSize.height)
            snapshot.isUserInteractionEnabled = false
            detailClip.addSubview(snapshot)
        } else {
            detailClip.addSubview(makeCommentSkeletonView(
                frame: CGRect(origin: .zero, size: CGSize(width: rootSize.width, height: contentHeight)),
                isDark: savedPortraitIsDark
            ))
        }

        holder.addSubview(detailClip)
        return holder
    }

    private func makeCommentSkeletonView(frame: CGRect, isDark: Bool) -> UIView {
        let bgColor = isDark
            ? UIColor(red: 0.06, green: 0.06, blue: 0.06, alpha: 1.0)
            : UIColor(red: 0.965, green: 0.969, blue: 0.976, alpha: 1.0)
        let cardColor = isDark
            ? UIColor(white: 0.13, alpha: 1.0)
            : UIColor(white: 1.0, alpha: 1.0)
        let barColor = isDark
            ? UIColor(white: 0.22, alpha: 1.0)
            : UIColor(white: 0.90, alpha: 1.0)
        let dividerColor = isDark
            ? UIColor(white: 0.18, alpha: 1.0)
            : UIColor(white: 0.91, alpha: 1.0)

        let container = UIView(frame: frame)
        container.backgroundColor = bgColor
        container.isUserInteractionEnabled = false

        let width = frame.width
        let tabBar = UIView(frame: CGRect(x: 0, y: 0, width: width, height: 44))
        tabBar.backgroundColor = cardColor
        container.addSubview(tabBar)

        let tab1 = UIView(frame: CGRect(x: 16, y: 11, width: 52, height: 22))
        tab1.backgroundColor = barColor
        tab1.layer.cornerRadius = 11
        tabBar.addSubview(tab1)

        let tab2 = UIView(frame: CGRect(x: 78, y: 11, width: 72, height: 22))
        tab2.backgroundColor = barColor
        tab2.layer.cornerRadius = 11
        tabBar.addSubview(tab2)

        let inputPill = UIView(frame: CGRect(x: 164, y: 8, width: max(60, width - 224), height: 28))
        inputPill.backgroundColor = bgColor
        inputPill.layer.cornerRadius = 14
        tabBar.addSubview(inputPill)

        let sep = UIView(frame: CGRect(x: 0, y: 44, width: width, height: 0.5))
        sep.backgroundColor = dividerColor
        container.addSubview(sep)

        let headerTitle = UIView(frame: CGRect(x: 16, y: 58, width: 68, height: 14))
        headerTitle.backgroundColor = barColor
        headerTitle.layer.cornerRadius = 4
        container.addSubview(headerTitle)

        let sortPill = UIView(frame: CGRect(x: max(100, width - 104), y: 53, width: 88, height: 24))
        sortPill.backgroundColor = barColor
        sortPill.layer.cornerRadius = 12
        container.addSubview(sortPill)

        var y: CGFloat = 88
        var index = 0
        while y < frame.height && index < 6 {
            let cardHeight: CGFloat = index % 2 == 0 ? 128 : 104
            let card = UIView(frame: CGRect(x: 12, y: y, width: max(0, width - 24), height: cardHeight))
            card.backgroundColor = cardColor
            card.layer.cornerRadius = 14
            container.addSubview(card)

            let avatar = UIView(frame: CGRect(x: 12, y: 12, width: 34, height: 34))
            avatar.backgroundColor = barColor
            avatar.layer.cornerRadius = 17
            card.addSubview(avatar)

            let name = UIView(frame: CGRect(x: 56, y: 15, width: 92, height: 12))
            name.backgroundColor = barColor
            name.layer.cornerRadius = 4
            card.addSubview(name)

            let time = UIView(frame: CGRect(x: 56, y: 33, width: 48, height: 9))
            time.backgroundColor = barColor
            time.layer.cornerRadius = 4
            card.addSubview(time)

            let line1 = UIView(frame: CGRect(x: 56, y: 54, width: max(40, card.bounds.width - 72), height: 12))
            line1.backgroundColor = barColor
            line1.layer.cornerRadius = 4
            card.addSubview(line1)

            if cardHeight > 110 {
                let line2 = UIView(frame: CGRect(x: 56, y: 74, width: max(40, (card.bounds.width - 72) * 0.68), height: 12))
                line2.backgroundColor = barColor
                line2.layer.cornerRadius = 4
                card.addSubview(line2)
            }

            let metaY = cardHeight - 28
            let reply = UIView(frame: CGRect(x: 56, y: metaY, width: 44, height: 11))
            reply.backgroundColor = barColor
            reply.layer.cornerRadius = 4
            card.addSubview(reply)

            let like = UIView(frame: CGRect(x: max(112, card.bounds.width - 68), y: metaY, width: 48, height: 11))
            like.backgroundColor = barColor
            like.layer.cornerRadius = 4
            card.addSubview(like)

            y += cardHeight + 10
            index += 1
        }

        return container
    }

    private func flushPendingOrientationMask() {
        guard let pending = pendingOrientationMask else { return }
        pendingOrientationMask = nil
        applyOrientationMask(pending)
    }

    private func isSingleLandscapeMask(_ mask: UIInterfaceOrientationMask) -> Bool {
        mask == .landscapeRight || mask == .landscapeLeft || mask == .landscape
    }

    private func mask(for orientation: UIInterfaceOrientation) -> UIInterfaceOrientationMask {
        switch orientation {
        case .landscapeLeft: return .landscapeLeft
        case .landscapeRight: return .landscapeRight
        default: return .portrait
        }
    }

    private func landscapeOrientation(for mask: UIInterfaceOrientationMask) -> UIInterfaceOrientation {
        if mask == .landscapeLeft {
            return .landscapeLeft
        }
        return .landscapeRight
    }

    private func angle(for orientation: UIInterfaceOrientation) -> CGFloat {
        switch orientation {
        case .landscapeRight: return .pi * 0.5
        case .landscapeLeft: return -.pi * 0.5
        default: return 0
        }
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
        if let activeModalVC = modalLandscapeVC, activeModalVC.systemBarsVisible != visible {
            activeModalVC.systemBarsVisible = visible
            UIView.animate(withDuration: 0.2) {
                activeModalVC.setNeedsStatusBarAppearanceUpdate()
            }
            activeModalVC.setNeedsUpdateOfHomeIndicatorAutoHidden()
        }
        if systemBarsVisible != visible {
            systemBarsVisible = visible
            if let lvc = landscapeVC {
                lvc.barsHidden = !visible
            }
            if !isTransitioning {
                if inDualWindowLandscape, let lvc = landscapeVC {
                    UIView.animate(withDuration: 0.2) {
                        lvc.setNeedsStatusBarAppearanceUpdate()
                    }
                    lvc.setNeedsUpdateOfHomeIndicatorAutoHidden()
                } else {
                    UIView.animate(withDuration: 0.2) {
                        self.setNeedsStatusBarAppearanceUpdate()
                    }
                    setNeedsUpdateOfHomeIndicatorAutoHidden()
                }
            }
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
            if let lvc = landscapeVC {
                lvc.darkStatusBarIcons = next
            }
            if !isTransitioning {
                if inDualWindowLandscape, let lvc = landscapeVC {
                    lvc.setNeedsStatusBarAppearanceUpdate()
                } else {
                    setNeedsStatusBarAppearanceUpdate()
                }
            }
        }
        if let activeModalVC = modalLandscapeVC, activeModalVC.statusBarDarkIcons != next {
            activeModalVC.statusBarDarkIcons = next
            activeModalVC.setNeedsStatusBarAppearanceUpdate()
        }
    }
}
