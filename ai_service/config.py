import os

class Settings:
    # Service Network
    HOST: str = os.getenv("AI_SERVICE_HOST", "0.0.0.0")
    PORT: int = int(os.getenv("AI_SERVICE_PORT", "8000"))
    
    # Internal Auth between Node.js and Python
    AI_API_KEY: str = os.getenv("AI_API_KEY", "gps_tracker_ai_secret_key_2026")
    
    # Model parameters for Isolation Forest
    CONTAMINATION: float = float(os.getenv("IF_CONTAMINATION", "0.15"))  # Expected anomaly ratio ~15%
    N_ESTIMATORS: int = int(os.getenv("IF_N_ESTIMATORS", "100"))
    RANDOM_STATE: int = 42
    
    # Trip Segmentation thresholds
    MAX_GAP_SECONDS: float = 600.0  # 10 minutes gap between consecutive points breaks a trip
    MIN_MOVING_SPEED_KMH: float = 1.0  # Filter out GPS drift when stationary
    MIN_POINTS_PER_TRIP: int = 3  # Minimum points required to extract statistical features
    
    # ThingSpeak default channel
    DEFAULT_CHANNEL_ID: str = "3348114"

settings = Settings()
