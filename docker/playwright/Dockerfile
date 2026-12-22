FROM mcr.microsoft.com/playwright:v1.56.0-noble
USER root
RUN mkdir -p /opt/playwright-server \
    && npm install --prefix /opt/playwright-server playwright@1.56.0 \
    && npm cache clean --force
USER pwuser
WORKDIR /home/pwuser
EXPOSE 3000
ENTRYPOINT ["/opt/playwright-server/node_modules/.bin/playwright", "run-server", "--host", "0.0.0.0", "--port", "3000"]
