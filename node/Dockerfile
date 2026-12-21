# SPDX-License-Identifier: MPL-2.0
FROM python:3.13-alpine
WORKDIR /app
RUN pip install --no-cache-dir websockets==16.0
COPY relay.py keeper.py sky.py ./
USER 65534:65534
ENV BIND=0.0.0.0
EXPOSE 8765
CMD ["python","-B","-u","relay.py"]
