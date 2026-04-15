import uvicorn


if __name__ == "__main__":
    # Reload mode is useful here because the service is a local development mock.
    uvicorn.run("app.main:app", host="0.0.0.0", port=8000, reload=True)
