"use client";

import { useEffect } from "react";
import { useRouter } from "next/navigation";
import { Button } from "@/components/ui/button";
import { useAuthStore } from "@/stores/auth-store";
import { Ticket, ArrowRight } from "lucide-react";

export default function HomePage() {
  const router = useRouter();
  const { isAuthenticated, isLoading } = useAuthStore();

  useEffect(() => {
    if (!isLoading && isAuthenticated) {
      router.replace("/events");
    }
  }, [isAuthenticated, isLoading, router]);

  if (!isLoading && isAuthenticated) return null;

  return (
    <div className="min-h-screen bg-white">
      {/* Navbar */}
      <header className="sticky top-0 z-50 border-b bg-white/80 backdrop-blur-xl">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-6">
          <div className="flex items-center gap-2.5">
            <span className="text-2xl">🎫</span>
            <span className="text-xl font-extrabold tracking-tight bg-gradient-to-r from-primary to-indigo-600 bg-clip-text text-transparent">
              Ticket Booking
            </span>
          </div>
          <div className="flex items-center gap-3">
            <Button variant="ghost" size="sm" onClick={() => router.push("/login")}>
              Sign In
            </Button>
            <Button size="sm" onClick={() => router.push("/register")} className="shadow-md shadow-primary/25">
              Sign Up
            </Button>
          </div>
        </div>
      </header>

      {/* Hero Section */}
      <section className="relative overflow-hidden">
        <div className="absolute inset-0 bg-gradient-to-br from-primary/5 via-white to-indigo-50" />
        <div className="absolute top-0 right-0 w-[500px] h-[500px] bg-gradient-to-br from-primary/10 to-violet-200/30 rounded-full blur-3xl -translate-y-1/2 translate-x-1/4" />

        <div className="relative mx-auto max-w-6xl px-4 sm:px-6 pt-20 pb-24">
          <div className="space-y-8 max-w-2xl">
            <h1 className="text-4xl sm:text-5xl lg:text-6xl font-extrabold tracking-tight leading-[1.1]">
              Book Your Next
              <br />
              <span className="bg-gradient-to-r from-primary via-indigo-500 to-violet-500 bg-clip-text text-transparent">
                Unforgettable
              </span>
              <br />
              Experience
            </h1>
            <p className="text-lg text-muted-foreground max-w-lg leading-relaxed">
              Discover concerts, sports, theater and more. Secure your tickets instantly with smart seat selection, dynamic pricing, and multi-provider payments.
            </p>
            <div className="flex flex-wrap gap-3">
              <Button size="lg" onClick={() => router.push("/register")} className="h-12 px-8 text-base font-bold shadow-lg shadow-primary/25 gap-2">
                Get Started Free <ArrowRight className="h-4 w-4" />
              </Button>
              <Button size="lg" variant="outline" onClick={() => router.push("/login")} className="h-12 px-8 text-base font-bold gap-2">
                <Ticket className="h-4 w-4" /> Browse Events
              </Button>
            </div>

            <div className="flex gap-8 pt-4">
              {[
                { value: "10K+", label: "Events" },
                { value: "500K+", label: "Tickets Sold" },
                { value: "99.9%", label: "Uptime" },
                { value: "4.9★", label: "Rating" },
              ].map((stat) => (
                <div key={stat.label}>
                  <p className="text-2xl font-extrabold text-foreground">{stat.value}</p>
                  <p className="text-xs text-muted-foreground font-medium">{stat.label}</p>
                </div>
              ))}
            </div>
          </div>
        </div>
      </section>

      {/* Footer */}
      <footer className="py-12 bg-slate-900 text-slate-400">
        <div className="mx-auto max-w-6xl px-4 sm:px-6 text-center">
          <p className="text-sm">&copy; 2026 Ticket Booking. All rights reserved.</p>
        </div>
      </footer>
    </div>
  );
}
