"""OpenCV camera and MediaPipe adapter."""

from pathlib import Path
from time import monotonic_ns

from .core import Point, Pose


LANDMARKS = (
    "nose", "left_eye_inner", "left_eye", "left_eye_outer", "right_eye_inner",
    "right_eye", "right_eye_outer", "left_ear", "right_ear", "left_mouth",
    "right_mouth", "left_shoulder", "right_shoulder", "left_elbow", "right_elbow",
    "left_wrist", "right_wrist", "left_pinky", "right_pinky", "left_index",
    "right_index", "left_thumb", "right_thumb", "left_hip", "right_hip",
    "left_knee", "right_knee", "left_ankle", "right_ankle", "left_heel",
    "right_heel", "left_foot_index", "right_foot_index",
)
CONNECTIONS = (
    (11, 12), (11, 13), (13, 15), (12, 14), (14, 16), (11, 23), (12, 24),
    (23, 24), (23, 25), (25, 27), (27, 29), (29, 31),
    (24, 26), (26, 28), (28, 30), (30, 32),
)
SKELETON_JOINTS = tuple(sorted({index for edge in CONNECTIONS for index in edge}))


def convert_pose(result, width, height, timestamp_ms):
    landmarks = {}
    poses = result.pose_landmarks
    if poses:
        x_scale, y_scale = width - 1, height - 1
        for name, landmark in zip(LANDMARKS, poses[0]):
            x, y = landmark.x, landmark.y
            if 0 <= x <= 1 and 0 <= y <= 1:
                confidence = min(landmark.visibility or 0, landmark.presence or 0)
                landmarks[name] = Point(x * x_scale, y * y_scale, confidence)
    return Pose(timestamp_ms, landmarks)


def draw_skeleton(cv2, frame, pose):
    pixels = {}
    for index in SKELETON_JOINTS:
        point = pose.point(LANDMARKS[index])
        if point is not None:
            pixels[index] = (round(point.x), round(point.y))
    for start, end in CONNECTIONS:
        if start in pixels and end in pixels:
            cv2.line(frame, pixels[start], pixels[end], (60, 230, 120), 2)


def create_detector(model_path):
    if not Path(model_path).is_file():
        raise ValueError(f"Pose Landmarker model file was not found at {model_path}")
    import mediapipe as mp

    vision = mp.tasks.vision
    options = vision.PoseLandmarkerOptions(
        base_options=mp.tasks.BaseOptions(model_asset_path=str(model_path)),
        running_mode=vision.RunningMode.VIDEO,
        num_poses=1,
    )
    return vision.PoseLandmarker.create_from_options(options)


def detect_pose(cv2, detector, frame, timestamp_ms):
    import mediapipe as mp

    rgb = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
    image = mp.Image(image_format=mp.ImageFormat.SRGB, data=rgb)
    result = detector.detect_for_video(image, timestamp_ms)
    height, width = frame.shape[:2]
    return convert_pose(result, width, height, timestamp_ms)


def run_camera(model_path, camera_index, render, key_pressed, mouse_clicked=None):
    import cv2

    window = "PoseFit"
    camera = cv2.VideoCapture(camera_index)
    try:
        if not camera.isOpened():
            raise RuntimeError(f"Camera {camera_index} could not be opened")
        cv2.namedWindow(window)
        if mouse_clicked is not None:
            def on_mouse(event, x, y, flags, userdata):
                if event == cv2.EVENT_LBUTTONDOWN:
                    mouse_clicked(x, y)

            cv2.setMouseCallback(window, on_mouse)
        with create_detector(model_path) as detector:
            last_ms = -1
            while True:
                success, frame = camera.read()
                if not success:
                    raise RuntimeError("The camera stopped returning frames")
                last_ms = max(last_ms + 1, monotonic_ns() // 1_000_000)
                pose = detect_pose(cv2, detector, frame, last_ms)
                draw_skeleton(cv2, frame, pose)
                render(cv2, frame, pose)
                cv2.imshow(window, frame)
                if key_pressed(cv2.waitKey(1) & 0xFF) or cv2.getWindowProperty(window, cv2.WND_PROP_VISIBLE) < 1:
                    break
    finally:
        camera.release()
        cv2.destroyAllWindows()
