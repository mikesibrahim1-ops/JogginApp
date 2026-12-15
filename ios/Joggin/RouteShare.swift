import MapKit
import SwiftUI
import UIKit

/// The map picture added to a shared activity (Android generateRouteBitmap): the route on a
/// map, a shadow under the line, green start and red finish dots, a small "Joggin 🏃" mark,
/// and for a hand-drawn route a dashed line under a purple "added by hand" banner.
/// A rendered JPEG carries no location metadata.
enum RouteImage {
    static let size = CGSize(width: 600, height: 400)
    private static let pad: CGFloat = 24

    static func make(_ route: SavedRoute, colour: UIColor) async -> UIImage? {
        let lines = RunMath.segments(route.points).filter { $0.count >= 2 }
        guard !lines.isEmpty, route.points.count >= 2 else { return nil }
        let lats = route.points.map(\.lat), lons = route.points.map(\.lon)
        guard let minLat = lats.min(), let maxLat = lats.max(), let minLon = lons.min(), let maxLon = lons.max() else { return nil }
        // 10 % margin so the dots never sit on the edge (as Android).
        let span = MKCoordinateSpan(latitudeDelta: max((maxLat - minLat) * 1.1, 0.002),
                                    longitudeDelta: max((maxLon - minLon) * 1.1, 0.002))
        let options = MKMapSnapshotter.Options()
        options.region = MKCoordinateRegion(center: CLLocationCoordinate2D(latitude: (minLat + maxLat) / 2,
                                                                           longitude: (minLon + maxLon) / 2), span: span)
        options.size = CGSize(width: size.width - 2 * pad, height: size.height - 2 * pad)
        options.pointOfInterestFilter = .excludingAll
        options.traitCollection = UITraitCollection(userInterfaceStyle: .light)
        guard let shot = try? await MKMapSnapshotter(options: options).start() else { return nil }

        let manual = route.manual == true
        let banner: CGFloat = manual ? 44 : 0
        let format = UIGraphicsImageRendererFormat()
        format.scale = 2
        return UIGraphicsImageRenderer(size: CGSize(width: size.width, height: size.height + banner), format: format).image { ctx in
            let g = ctx.cgContext
            // Map, filling the frame; the route sits inside the padding.
            UIColor(white: 0.93, alpha: 1).setFill()
            g.fill(CGRect(x: 0, y: banner, width: size.width, height: size.height))
            shot.image.draw(in: CGRect(x: pad, y: banner + pad, width: options.size.width, height: options.size.height))
            func at(_ p: Point) -> CGPoint {
                let q = shot.point(for: CLLocationCoordinate2D(latitude: p.lat, longitude: p.lon))
                return CGPoint(x: q.x + pad, y: q.y + pad + banner)
            }
            func path(_ dx: CGFloat) -> UIBezierPath {
                let b = UIBezierPath()
                for line in lines {
                    b.move(to: at(line[0]).applying(.init(translationX: dx, y: dx)))
                    for p in line.dropFirst() { b.addLine(to: at(p).applying(.init(translationX: dx, y: dx))) }
                }
                b.lineCapStyle = .round; b.lineJoinStyle = .round
                return b
            }
            let shadow = path(2); shadow.lineWidth = 5
            UIColor(white: 0, alpha: 0.31).setStroke(); shadow.stroke()
            let main = path(0); main.lineWidth = 4
            if manual { main.setLineDash([9, 8], count: 2, phase: 0) }
            colour.setStroke(); main.stroke()
            for (p, c) in [(route.points[0], UIColor(red: 0x43 / 255, green: 0xA0 / 255, blue: 0x47 / 255, alpha: 1)),
                           (route.points[route.points.count - 1], UIColor(red: 0xE5 / 255, green: 0x39 / 255, blue: 0x35 / 255, alpha: 1))] {
                let o = at(p)
                c.setFill(); UIBezierPath(ovalIn: CGRect(x: o.x - 6, y: o.y - 6, width: 12, height: 12)).fill()
                UIColor.white.setFill(); UIBezierPath(ovalIn: CGRect(x: o.x - 3, y: o.y - 3, width: 6, height: 6)).fill()
            }
            let mark = NSAttributedString(string: "Joggin 🏃", attributes: [
                .font: UIFont.boldSystemFont(ofSize: 13), .foregroundColor: UIColor(white: 0.2, alpha: 0.8)])
            mark.draw(at: CGPoint(x: size.width - mark.size().width - 10, y: banner + size.height - mark.size().height - 6))
            if manual {
                UIColor(red: 0x6A / 255, green: 0x1B / 255, blue: 0x9A / 255, alpha: 1).setFill()
                g.fill(CGRect(x: 0, y: 0, width: size.width, height: banner))
                let label = NSAttributedString(string: "ADDED BY HAND • NOT GPS TRACKED", attributes: [
                    .font: UIFont.boldSystemFont(ofSize: 14), .foregroundColor: UIColor.white])
                label.draw(at: CGPoint(x: (size.width - label.size().width) / 2, y: (banner - label.size().height) / 2))
            }
        }
    }
}

/// Share button for an activity: the text, plus the map picture when "Include map when
/// sharing" is on (Android share_with_map, default on). Counts as shared (the share medal)
/// only when the share sheet reports it was actually sent, as Android's ShareSentReceiver.
struct ShareRouteButton<Label: View>: View {
    let s: AppStrings
    let route: SavedRoute
    @ViewBuilder var label: () -> Label
    @EnvironmentObject private var store: RouteStore
    @AppStorage("share_with_map") private var withMap = true
    @AppStorage(RouteColours.storageKey) private var routeColour = 0
    @State private var busy = false

    var body: some View {
        Button {
            busy = true
            Task {
                var items: [Any] = [s.shareText(route)]
                if withMap, let image = await RouteImage.make(route, colour: UIColor(RouteColours.colour(routeColour))) {
                    items.append(image)
                }
                busy = false
                present(items)
            }
        } label: {
            if busy { ProgressView() } else { label() }
        }
        .disabled(busy)
    }

    private func present(_ items: [Any]) {
        let sheet = UIActivityViewController(activityItems: items, applicationActivities: nil)
        let r = route
        sheet.completionWithItemsHandler = { _, completed, _, _ in
            if completed { Task { @MainActor in store.markShared(r) } }
        }
        guard let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene })
                .first(where: { $0.activationState == .foregroundActive }),
              var top = scene.keyWindow?.rootViewController else { return }
        while let next = top.presentedViewController { top = next }
        // iPad needs an anchor; on iPhone this is ignored.
        sheet.popoverPresentationController?.sourceView = top.view
        top.present(sheet, animated: true)
    }
}
