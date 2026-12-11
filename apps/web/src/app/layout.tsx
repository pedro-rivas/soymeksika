import type { Metadata, Viewport } from "next";
import { Geist } from "next/font/google";
import { Analytics } from "@vercel/analytics/next";
import "./globals.css";

const geistSans = Geist({
  variable: "--font-geist-sans",
  subsets: ["latin"],
});

export const metadata: Metadata = {
  title: "SoyMeksika",
  description:
    "SoyMeksika es un juego para Android: toca lo más rápido que puedas en 60 segundos, compite en eventos semanales, sube en el ranking en vivo y gana trofeos e insignias.",
};

export const viewport: Viewport = {
  themeColor: "#16121c",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="es" className={`${geistSans.variable} h-full antialiased`}>
      <body className="min-h-full flex flex-col">
        {children}
        <Analytics />
      </body>
    </html>
  );
}
