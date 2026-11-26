import SwiftUI
import composeApp

struct ContentView: View {
    var body: some View {
        ComposeView()
            .ignoresSafeArea(.all)
    }
}

/// 承载 Compose Multiplatform 的 UIKit 桥接视图
struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        AppKt.App()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
