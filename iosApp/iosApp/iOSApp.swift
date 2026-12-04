import SwiftUI
import FirebaseCore
import FirebaseAuth
import FirebaseFirestore
import FirebaseMessaging
import Shared
import UserNotifications
import GoogleSignIn

class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey : Any]? = nil
    ) -> Bool {
        FirebaseApp.configure()
        FirebaseRepositories.shared.initialize()
        IosReportExporter.install()
        IosWeatherService.install()
        UNUserNotificationCenter.current().delegate = self
        Messaging.messaging().delegate = IosPushDevice.shared
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken token: Data) {
        Messaging.messaging().apnsToken = token
        IosPushDevice.shared.refresh()
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter, willPresent notification: UNNotification,
        withCompletionHandler completion: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completion(IosPushDevice.shared.route(notification.request.content.userInfo) == nil ? [] : [.banner, .list, .sound])
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
        withCompletionHandler completion: @escaping () -> Void
    ) {
        if let route = IosPushDevice.shared.route(response.notification.request.content.userInfo) {
            PhoneNotificationRouter.shared.open(target: route)
        }
        completion()
    }

}

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var delegate

    var body: some Scene {
        WindowGroup {
            ContentView()
                .onReceive(NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)) { _ in
                    IosPushDevice.shared.refresh()
                    IosReceiptPhotoQueue.shared.retryPending()
                }
                .onOpenURL { url in
                    _ = GIDSignIn.sharedInstance.handle(url)
                }
        }
    }
}

final class IosPushDevice: NSObject, MessagingDelegate {
    static let shared = IosPushDevice()
    private let settings = UserDefaults.standard
    private let emailKey = "astrag.push.email"
    private let installationKey = "astrag.push.installation"
    private var activeEmail: String { settings.string(forKey: emailKey) ?? "" }

    func bind(email: String) {
        let email = email.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if email.isEmpty {
            release {}
            return
        }
        if activeEmail != email {
            UNUserNotificationCenter.current().removeAllDeliveredNotifications()
        }
        settings.set(email, forKey: emailKey)
        IosReceiptPhotoQueue.shared.retryPending()
        let center = UNUserNotificationCenter.current()
        center.getNotificationSettings { settings in
            if settings.authorizationStatus == .notDetermined {
                center.requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in
                    DispatchQueue.main.async { self.refresh() }
                }
            } else {
                DispatchQueue.main.async { self.refresh() }
            }
        }
    }

    func refresh() {
        guard !activeEmail.isEmpty, Auth.auth().currentUser?.email?.lowercased() == activeEmail else { return }
        if !UIApplication.shared.isRegisteredForRemoteNotifications {
            UIApplication.shared.registerForRemoteNotifications()
        }
        guard Messaging.messaging().apnsToken != nil else { return }
        Messaging.messaging().token { token, _ in
            if let token = token { self.register(token) }
        }
    }

    func release(completion: @escaping () -> Void) {
        let previous = activeEmail
        settings.removeObject(forKey: emailKey)
        UNUserNotificationCenter.current().removeAllDeliveredNotifications()
        guard let id = settings.string(forKey: installationKey), let uid = Auth.auth().currentUser?.uid,
              !previous.isEmpty else { completion(); return }
        let db = Firestore.firestore()
        let device = db.collection("PushCihazlari").document(id)
        db.runTransaction({ transaction, errorPointer in
            do {
                let row = try transaction.getDocument(device).data()
                if row?["email"] as? String == previous && row?["uid"] as? String == uid {
                    transaction.deleteDocument(device)
                }
                return nil
            } catch {
                errorPointer?.pointee = error as NSError
                return nil
            }
        }) { _, error in
            if error == nil { completion() }
            else { Messaging.messaging().deleteToken { _ in completion() } }
        }
    }

    func messaging(_ messaging: Messaging, didReceiveRegistrationToken token: String?) {
        if let token = token { register(token) }
    }

    func route(_ payload: [AnyHashable: Any]) -> PhoneNotificationRoute? {
        var data: [String: String] = [:]
        for (key, value) in payload {
            if let key = key as? String, let value = value as? String { data[key] = value }
        }
        return PhoneNotificationRouteKt.phoneNotificationTarget(
            data: data, activeEmail: activeEmail, authenticatedEmail: Auth.auth().currentUser?.email
        )
    }

    private func register(_ token: String) {
        let email = activeEmail
        guard !token.isEmpty, !email.isEmpty,
              let user = Auth.auth().currentUser, user.email?.lowercased() == email else { return }
        let uid = user.uid
        UNUserNotificationCenter.current().getNotificationSettings { settings in
            DispatchQueue.main.async {
                guard self.activeEmail == email, Auth.auth().currentUser?.uid == uid else { return }
                let id = self.settings.string(forKey: self.installationKey) ?? UUID().uuidString
                self.settings.set(id, forKey: self.installationKey)
                let enabled = settings.authorizationStatus == .authorized || settings.authorizationStatus == .provisional
                Firestore.firestore().collection("PushCihazlari").document(id).setData([
                    "email": email, "uid": uid, "token": token, "enabled": enabled,
                    "platform": "ios", "updatedAt": FieldValue.serverTimestamp()
                ])
            }
        }
    }
}
