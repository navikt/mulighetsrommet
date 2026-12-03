import { Search } from "@navikt/ds-react";
import { ComponentProps, useEffect, useRef, useState } from "react";

interface Props extends Omit<ComponentProps<typeof Search>, "value" | "defaultValue" | "onChange"> {
  value: string;
  onChange: (value: string) => void;
}

export function DebouncedSearch({ value, onChange, ...props }: Props) {
  const [inputValue, setInputValue] = useState(value);
  const timeout = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
  const emittedValue = useRef<string | undefined>(undefined);

  useEffect(() => {
    const acknowledged = value === emittedValue.current;
    emittedValue.current = undefined;
    if (!acknowledged) {
      clearTimeout(timeout.current);
      setInputValue(value);
    }
  }, [value]);

  useEffect(() => () => clearTimeout(timeout.current), []);

  return (
    <Search
      {...props}
      value={inputValue}
      onChange={(nextValue) => {
        setInputValue(nextValue);
        clearTimeout(timeout.current);
        timeout.current = setTimeout(() => {
          const trimmedValue = nextValue.trim();
          emittedValue.current = trimmedValue;
          onChange(trimmedValue);
        }, 300);
      }}
    />
  );
}
