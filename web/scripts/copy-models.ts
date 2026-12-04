// Kopiuje modele rozpoznawania twarzy do public/models, zeby dzialaly bez internetu.
import { copyFileSync, existsSync, mkdirSync } from "node:fs";

const src = "node_modules/@vladmandic/human/models";
const dst = "public/models";
mkdirSync(dst, { recursive: true });
for (const name of ["blazeface", "facemesh", "faceres"]) {
  for (const ext of ["json", "bin"]) {
    const file = `${name}.${ext}`;
    if (!existsSync(`${dst}/${file}`)) copyFileSync(`${src}/${file}`, `${dst}/${file}`);
  }
}
console.log("Modele twarzy gotowe w public/models");
