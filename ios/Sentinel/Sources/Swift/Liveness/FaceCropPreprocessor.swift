import Vision
import CoreVideo
import CoreImage

/// Detects and crops the largest face from a CVPixelBuffer, resizing to 112×112.
/// Returns nil if no face is detected.
internal struct FaceCropPreprocessor {

    private static let ciContext = CIContext()

    func detectAndCrop(_ pixelBuffer: CVPixelBuffer) -> CVPixelBuffer? {
        let request = VNDetectFaceRectanglesRequest()
        let handler = VNImageRequestHandler(cvPixelBuffer: pixelBuffer, options: [:])
        guard (try? handler.perform([request])) != nil,
              let observations = request.results,
              let face = observations.max(by: { $0.boundingBox.width * $0.boundingBox.height < $1.boundingBox.width * $1.boundingBox.height })
        else { return nil }

        // Crop and resize to 112×112
        let ciImage = CIImage(cvPixelBuffer: pixelBuffer)
        let imageSize = CGSize(width: CVPixelBufferGetWidth(pixelBuffer),
                               height: CVPixelBufferGetHeight(pixelBuffer))

        // VN bounding box is normalized with origin at bottom-left; convert to UIKit coords
        let bb = face.boundingBox
        let cropRect = CGRect(
            x: bb.origin.x * imageSize.width,
            y: (1 - bb.origin.y - bb.height) * imageSize.height,
            width: bb.width * imageSize.width,
            height: bb.height * imageSize.height
        )

        let cropped = ciImage.cropped(to: cropRect)
        let scaled = cropped.transformed(by: CGAffineTransform(
            scaleX: 112 / cropRect.width,
            y: 112 / cropRect.height
        ))
        let translated = scaled.transformed(by: CGAffineTransform(
            translationX: -scaled.extent.origin.x,
            y: -scaled.extent.origin.y
        ))

        var outputBuffer: CVPixelBuffer?
        CVPixelBufferCreate(kCFAllocatorDefault, 112, 112,
                            kCVPixelFormatType_32BGRA, nil, &outputBuffer)
        guard let output = outputBuffer else { return nil }
        FaceCropPreprocessor.ciContext.render(translated, to: output)
        return output
    }
}
