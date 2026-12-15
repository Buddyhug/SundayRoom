FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    TEMP=/tmp

WORKDIR /opt/sundayroom

COPY prototype ./prototype
COPY app/src/main/assets ./app/src/main/assets

RUN addgroup --system sundayroom \
    && adduser --system --ingroup sundayroom --home /home/sundayroom sundayroom \
    && mkdir /data \
    && chown sundayroom:sundayroom /data

USER sundayroom

EXPOSE 3000
VOLUME ["/data"]

HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
    CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:3000/healthz', timeout=2)"

ENTRYPOINT ["python", "prototype/Start_Sunday_Room.py"]
CMD ["--host", "0.0.0.0", "--port", "3000", "--state-file", "/data/companion-state.json"]
