# Kept as a single simple stage (no separate nginx stage) so the whole thing
# is easy to read end to end; a real production deployment would typically
# build static files and serve them with nginx instead of `vite preview`.
FROM node:20-alpine
WORKDIR /app

COPY package.json package-lock.json* ./
RUN npm install

COPY . .
RUN npm run build

EXPOSE 4173
CMD ["npx", "vite", "preview", "--host", "0.0.0.0", "--port", "4173"]
