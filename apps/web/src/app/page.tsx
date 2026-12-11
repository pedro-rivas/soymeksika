import Link from "next/link";
import { PLAY_STORE_URL } from "./site";

const FEATURES = [
  {
    title: "Eventos semanales",
    text: "Cada semana hay un evento nuevo. Inscríbete y te avisamos cuando empiece.",
  },
  {
    title: "Ranking en vivo",
    text: "Mira tu lugar contra jugadores de todo México en tiempo real.",
  },
  {
    title: "Trofeos e insignias",
    text: "Gana trofeos en los eventos y colecciona insignias en tu perfil.",
  },
] as const;

export default function Home() {
  return (
    <div className="flex min-h-screen flex-col bg-[#16121c] text-white">
      <main className="mx-auto flex w-full max-w-xl flex-1 flex-col justify-center gap-10 px-4 py-12 sm:py-16">
        <header className="flex flex-col gap-4">
          <p className="text-sm font-semibold uppercase tracking-widest text-[#FF4FAA]">
            Juego para Android
          </p>
          <h1 className="text-4xl font-extrabold tracking-tight sm:text-5xl">
            Soy<span className="text-[#E0007A]">Meksika</span>
          </h1>
          <p className="text-lg leading-relaxed text-zinc-200">
            Toca lo más rápido que puedas durante 60 segundos y demuestra
            quién es el más meksika.
          </p>
        </header>

        <ul className="flex flex-col gap-3">
          {FEATURES.map((f) => (
            <li
              key={f.title}
              className="rounded-2xl border border-white/10 border-l-4 border-l-[#E0007A] bg-white/5 px-4 py-3"
            >
              <h2 className="font-bold text-white">{f.title}</h2>
              <p className="mt-1 text-sm leading-relaxed text-zinc-300">
                {f.text}
              </p>
            </li>
          ))}
        </ul>

        <div className="flex flex-col gap-3">
          <a
            href={PLAY_STORE_URL}
            className="inline-flex min-h-12 items-center justify-center rounded-full bg-[#FFC83D] px-6 py-3 text-center text-base font-extrabold text-[#16121c] shadow-lg shadow-black/30 transition hover:bg-[#ffd666] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFC83D]"
          >
            Descárgalo en Google Play
          </a>
          <p className="text-center text-xs text-zinc-400">
            Gratis · Para mayores de 13 años · Inicia sesión con Google
          </p>
        </div>
      </main>

      <footer className="border-t border-white/10">
        <nav
          aria-label="Legal"
          className="mx-auto flex w-full max-w-xl flex-wrap justify-center gap-x-6 gap-y-2 px-4 py-6 text-sm"
        >
          <Link
            href="/privacidad"
            className="text-zinc-300 underline underline-offset-4 hover:text-white"
          >
            Aviso de privacidad
          </Link>
          <Link
            href="/privacidad#eliminar-cuenta"
            className="text-zinc-300 underline underline-offset-4 hover:text-white"
          >
            Eliminar mi cuenta
          </Link>
        </nav>
      </footer>
    </div>
  );
}
