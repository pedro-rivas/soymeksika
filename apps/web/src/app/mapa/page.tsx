import type { Metadata } from "next";
import { preconnect, prefetchDNS } from "react-dom";
import MapLoader from "../components/MapLoader";
import SocialLinks from "../components/SocialLinks";
import { readPins } from "../lib/pinsStore";

export const metadata: Metadata = {
  title: "Mapa | SoyMeksika",
};

export default async function MapaPage() {
  // Map tiles are only needed here, so warm the connection on this route only.
  preconnect("https://tiles.openfreemap.org", { crossOrigin: "anonymous" });
  prefetchDNS("https://tiles.openfreemap.org");

  const pins = await readPins();

  return (
    <main className="h-screen w-screen overflow-hidden">
      <SocialLinks />
      <MapLoader initialPins={pins} />
    </main>
  );
}
