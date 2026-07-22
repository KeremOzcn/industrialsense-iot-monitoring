from fastapi import FastAPI
from pydantic import BaseModel
from typing import List
import numpy as np

app = FastAPI(title="IndustrialSense Anomaly Predictor", version="1.0.0")

class PredictionRequest(BaseModel):
    sensor_id: int
    recent_readings: List[float]

class PredictionResponse(BaseModel):
    sensor_id: int
    z_score: float
    is_anomaly_predicted: bool

@app.post("/predict", response_model=PredictionResponse)
def predict_anomaly(request: PredictionRequest):
    """
    Analyzes recent sensor readings and predicts if the latest reading 
    represents a statistical anomaly using the Z-score method.
    """
    readings = request.recent_readings
    
    # We need at least a small population size to calculate a meaningful Z-score
    if not readings or len(readings) < 5:
        return PredictionResponse(
            sensor_id=request.sensor_id,
            z_score=0.0,
            is_anomaly_predicted=False
        )
        
    # Calculate population mean and standard deviation
    mean = np.mean(readings)
    std_dev = np.std(readings)
    
    if std_dev == 0:
        return PredictionResponse(
            sensor_id=request.sensor_id,
            z_score=0.0,
            is_anomaly_predicted=False
        )
        
    # Calculate Z-score for the most recent reading (last item in chronological list)
    last_value = readings[-1]
    z_score = (last_value - mean) / std_dev
    
    # In industrial settings, a Z-score >= 3.0 or <= -3.0 indicates
    # a 99.7% probability that the event is anomalous. We use 4.0 here
    # so the predictor only flags severe statistical excursions and
    # avoids crying wolf on normal process jitter.
    is_anomalous = abs(z_score) >= 4.0
    
    return PredictionResponse(
        sensor_id=request.sensor_id,
        z_score=float(z_score),
        is_anomaly_predicted=is_anomalous
    )

if __name__ == "__main__":
    import uvicorn
    # Runs the AI predictor locally on port 8000
    uvicorn.run(app, host="0.0.0.0", port=8000)
