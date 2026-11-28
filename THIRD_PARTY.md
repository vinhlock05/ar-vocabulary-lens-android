# Dependencies and sources

Versions are pinned to keep the first prototype reproducible. This project has its own minimal camera renderer; ARCore documentation and samples were consulted as integration references.

| Component | Version / source |
|---|---|
| Android Gradle Plugin | 8.9.2 — Google Maven |
| Kotlin Android plugin | 2.0.21 — Kotlin/Gradle plugin repositories |
| Gradle Wrapper | 8.13 — https://github.com/gradle/gradle/tree/v8.13.0 (Apache-2.0; wrapper scripts retain notices) |
| ARCore SDK | 1.56.0 — https://developers.google.com/ar/develop/java/quickstart |
| MediaPipe Tasks Vision | 0.10.32 — https://ai.google.dev/edge/mediapipe/solutions/vision/object_detector/android |
| EfficientDet-Lite0 int8 | Google MediaPipe model version 1, 320×320 input, COCO labels |

Model documentation: https://ai.google.dev/edge/mediapipe/solutions/vision/object_detector

Pinned model download:
https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/int8/1/efficientdet_lite0.tflite

SHA-256 model:
`0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb`

SHA-256 Gradle Wrapper JAR:
`81a82aaea5abcc8ff68b3dfcb58b3c3c429378efd98e7433460610fecd7ae45f`

Reference for camera CPU image ownership, coordinate transforms and ML integration:
https://developers.google.com/ar/develop/java/machine-learning

Dependencies retain their own upstream licenses and terms; the source/model links above identify their provenance.
