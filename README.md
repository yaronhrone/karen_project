# karen_project — חנות שוקולד/עוגות/עוגיות

מיקרו-שירותים: `security` (users-service, אימות + הזמנות + מועדפים), `items-service` (קטלוג
מוצרים), `frontend` (React, מוגש דרך nginx). מתואמים יחד עם `docker-compose.yml`.

## הרצה מקומית

```bash
cp .env.example .env   # למלא ערכים אמיתיים
docker compose up --build -d
docker compose ps      # לוודא ש-4 הקונטיינרים healthy
```
פרונטאנד: http://localhost:3000 · items-service: http://localhost:8080 · users-service: http://localhost:8081

## Production

- **דומיין:** https://kerendiamonds.co.il (מצביע על Elastic IP קבוע, AWS `eu-central-1`). `www.kerendiamonds.co.il`
  ו-`kerendiamonds.xubi.org` מפנים אליו (ראו `Caddyfile`).
- **DNS:** הדומיין רשום ב-LiveDNS (בתוקף עד 15.11.2027). שרתי ה-DNS: `park1/park2.livedns.co.il`,
  ורשומות A ל-`@` ול-`www` מנוהלות ב"ניהול DNS מתקדם".
- **החלפת דומיין:** לעדכן את `Caddyfile`, את `FRONTEND_URL` ב-`.env` בשרת, את ה-GitHub Secrets
  `REACT_APP_USERS_API_URL` ו-`REACT_APP_ITEMS_API_URL`, ואת Authorized JavaScript origins ב-Google Cloud Console.
- **שרת:** EC2 `t3.micro`, Ubuntu 22.04, Docker + Docker Compose
- **CI/CD:** כל push ל-`main` מפעיל את `.github/workflows/deploy.yml` — בונה ודוחף images ל-GHCR
  (לא בונה על ה-EC2 עצמו, ה-RAM מוגבל מדי), ואז SSH-ית ל-EC2 ל-`docker compose pull && up -d`
  דרך `docker-compose.prod.yml` (מחליף `build:` ב-`image:` מ-GHCR).
- **SSH ידני לשרת:** `ssh -i ~/.ssh/karen-project-ec2.pem ubuntu@<Elastic IP>`
- **לוגים בשרת:** `cd /home/ubuntu/app && docker compose logs -f --tail=100`

## פתרון תקלות (Troubleshooting)

- **`deploy` job נכשל ב-GitHub Actions:** ודא ש-Security Group מאפשר SSH (22) מכל כתובת
  (`0.0.0.0/0`) — GitHub Actions רץ מ-IP-ים דינמיים, לא ניתן להגביל ל-IP קבוע אחד.
