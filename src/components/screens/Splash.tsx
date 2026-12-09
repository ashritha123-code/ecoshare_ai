'use client';

import React, { useEffect, useRef } from 'react';
import { Sparkles } from 'lucide-react';
import { motion } from 'framer-motion';

interface SplashProps {
  onFinish: () => void;
}

const SPLASH_DURATION_MS = 1600;

export default function Splash({ onFinish }: SplashProps) {
  const onFinishRef = useRef(onFinish);
  const finishedRef = useRef(false);

  onFinishRef.current = onFinish;

  useEffect(() => {
    const timer = window.setTimeout(() => {
      if (!finishedRef.current) {
        finishedRef.current = true;
        onFinishRef.current();
      }
    }, SPLASH_DURATION_MS);

    return () => {
      window.clearTimeout(timer);
    };
  }, []);

  return (
    <div className="fixed inset-0 z-50 flex flex-col items-center justify-center bg-slate-900 text-white select-none">
      {/* Background radial glow */}
      <div className="absolute w-[400px] h-[400px] bg-emerald-500/10 rounded-full blur-[80px]" />

      <motion.div
        initial={{ scale: 0.8, opacity: 0 }}
        animate={{ scale: 1, opacity: 1 }}
        transition={{ duration: 0.8, ease: 'easeOut' }}
        className="flex flex-col items-center z-10"
      >
        <div className="p-5 bg-emerald-500 rounded-3xl shadow-2xl shadow-emerald-500/30 animate-pulse mb-6">
          <Sparkles className="w-12 h-12 text-white" />
        </div>

        <h1 className="text-3xl font-black tracking-tight text-emerald-400">
          EcoShare <span className="text-white">AI</span>
        </h1>

        <p className="text-sm text-neutral-400 mt-2 font-medium tracking-wide">
          Resource Sharing & Food Redistribution
        </p>
      </motion.div>

      {/* Loading spinner */}
      <div className="absolute bottom-16 flex flex-col items-center">
        <div className="w-6 h-6 border-2 border-emerald-500/20 border-t-emerald-500 rounded-full animate-spin mb-2" />
        <span className="text-[10px] text-neutral-500 font-bold uppercase tracking-wider">
          Securing Connection...
        </span>
      </div>
    </div>
  );
}
