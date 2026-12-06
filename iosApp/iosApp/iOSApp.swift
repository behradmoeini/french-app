import SwiftUI
import Shared

@main
struct iOSApp: App {
    var body: some Scene {
        WindowGroup {
            // Compose draws edge to edge and handles the safe area and the keyboard itself.
            ComposeView().ignoresSafeArea(.all)
                // OAuth callbacks such as captef://auth/openrouter
                .onOpenURL { url in DeepLinks.shared.handle(url: url.absoluteString) }
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
