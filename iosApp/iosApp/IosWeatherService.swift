import CoreLocation
import Foundation
import Shared
import UIKit

final class IosWeatherService: NSObject, CLLocationManagerDelegate {
    static let shared = IosWeatherService()
    private let manager = CLLocationManager()
    private var completion: ((WeatherInfo?) -> Void)?
    private var timeout: Timer?
    private var generation = 0
    private var request: URLSessionDataTask?
    private let geocoder = CLGeocoder()

    static func install() {
        let service = shared
        service.manager.delegate = service
        service.manager.desiredAccuracy = kCLLocationAccuracyKilometer
        IosWeatherRegistry.shared.fetch = { result in
            service.fetch { value in _ = result(value) }
        }
        IosWeatherRegistry.shared.locationEnabled = {
            let status = service.manager.authorizationStatus
            return KotlinBoolean(value: CLLocationManager.locationServicesEnabled() && status != .denied && status != .restricted)
        }
        IosWeatherRegistry.shared.openSettings = {
            if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
        }
    }

    private func fetch(_ result: @escaping (WeatherInfo?) -> Void) {
        finish(nil)
        generation += 1
        completion = result
        guard CLLocationManager.locationServicesEnabled() else { finish(nil); return }
        timeout = Timer.scheduledTimer(withTimeInterval: 15, repeats: false) { [weak self] _ in self?.finish(nil) }
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .authorizedAlways, .authorizedWhenInUse: manager.requestLocation()
        default: finish(nil)
        }
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        guard completion != nil else { return }
        switch manager.authorizationStatus {
        case .authorizedAlways, .authorizedWhenInUse: manager.requestLocation()
        case .denied, .restricted: finish(nil)
        default: break
        }
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) { finish(nil) }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let location = locations.last, completion != nil else { finish(nil); return }
        let point = location.coordinate
        let version = generation
        guard let url = URL(string: "https://api.open-meteo.com/v1/forecast?latitude=\(point.latitude)&longitude=\(point.longitude)&current=temperature_2m,weather_code") else { finish(nil); return }
        var request = URLRequest(url: url)
        request.timeoutInterval = 8
        self.request = URLSession.shared.dataTask(with: request) { [weak self] data, _, error in
            guard error == nil, let data = data,
                  let json = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
                  let current = json["current"] as? [String: Any],
                  let temperature = current["temperature_2m"] as? Double,
                  let code = current["weather_code"] as? Int else {
                DispatchQueue.main.async { if self?.generation == version { self?.finish(nil) } }; return
            }
            DispatchQueue.main.async {
            guard let self = self, self.generation == version, self.completion != nil else { return }
            self.geocoder.reverseGeocodeLocation(location) { places, _ in
                let place = places?.first
                let city = place?.subAdministrativeArea ?? place?.administrativeArea ?? place?.locality ?? "Konumunuz"
                DispatchQueue.main.async {
                    guard self.generation == version else { return }
                    self.finish(WeatherInfo(city: city, temperatureC: temperature,
                        description: WeatherKt.weatherCodeDescription(code: Int32(code))))
                }
            }
            }
        }
        self.request?.resume()
    }

    private func finish(_ info: WeatherInfo?) {
        timeout?.invalidate()
        timeout = nil
        let result = completion
        completion = nil
        request?.cancel()
        request = nil
        geocoder.cancelGeocode()
        result?(info)
    }
}
